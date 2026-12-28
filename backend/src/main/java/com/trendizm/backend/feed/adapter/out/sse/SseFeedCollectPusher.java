package com.trendizm.backend.feed.adapter.out.sse;

import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse.LogLine;
import com.trendizm.backend.feed.application.port.out.external.FeedCollectPusher;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.time.Duration;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Deque;
import java.util.List;
import java.util.concurrent.locks.Condition;
import java.util.concurrent.locks.ReentrantLock;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.ContextClosedEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 마지막 수집의 로그와 상태를 서버 메모리에 들고 있다가 연결된 화면에 보낸다. 서버가 한 대라 메모리로 충분하다.
 * - 수집 작업은 메모리에 적기만 하고(start·pushStatus·pushLog), 보내기는 연결마다 하나씩 둔 스레드가 한다.
 *   로그는 파이프라인의 표준 오류를 읽는 스레드가 넘기는데, 그 스레드가 느린 화면을 기다리면 버퍼가 차서 Python이 멈춘다.
 * - 보내는 스레드는 SEND_INTERVAL마다 그동안 쌓인 로그를 묶고 상태는 마지막 것만 보낸다. 줄마다 따로 보내지 않는다.
 * - 연결 하나는 수집 한 번만 보낸다. 끝난 상태를 보내면 닫고, 다음 수집은 새로 연결해서 받는다.
 * - 보내는 스레드는 플랫폼 스레드다. 가상 스레드는 느린 화면에 쓰다 막힐 때 다른 가상 스레드(표준 오류 읽기 등)까지 막을 수 있다.
 */
@Slf4j
@Component
public class SseFeedCollectPusher implements FeedCollectPusher {

    /** 연결 하나를 최대한 유지하는 시간. 지나면 끊고 화면이 다시 연결한다(그때 로그인 상태를 다시 확인한다) */
    static final Duration TIMEOUT = Duration.ofMinutes(30);

    /** 동시에 열 수 있는 연결 수(관리자 모두 합쳐서). 넘으면 가장 오래된 연결을 닫는다 */
    static final int MAX_CONNECTIONS = 10;

    /**
     * 보내는 스레드의 최대 수. 느린 화면에 쓰다 막힌 연결은 밀려나도 스레드가 바로 끝나지 않으므로, 스레드가 끝날 때까지 센다.
     * 이만큼 차 있으면 새 연결을 받지 않는다
     */
    static final int MAX_THREADS = MAX_CONNECTIONS * 2;

    /** 들고 있는 최대 로그 줄 수. 넘으면 오래된 줄부터 버린다. 영상 3,129건을 처음 모을 때 약 3,200줄이 나온다 */
    static final int MAX_LOG_LINES = 10_000;

    /** log 이벤트 하나에 담는 최대 줄 수 */
    static final int MAX_LINES_PER_EVENT = 500;

    /** 한 번 보낸 뒤 다음에 보내기까지 두는 간격 */
    static final Duration SEND_INTERVAL = Duration.ofMillis(300);

    /**
     * 보낼 것이 없을 때 빈 신호(주석)를 보내는 간격. nginx는 60초 동안 아무것도 오가지 않으면 연결을 끊는다.
     * 브라우저가 닫은 연결도 이때 정리된다. 닫힌 뒤 첫 전송은 성공할 수 있어서 두 번째 신호까지 걸리기도 한다
     */
    static final Duration HEARTBEAT = Duration.ofSeconds(25);

    static final String LOG_EVENT = "log";
    static final String STATUS_EVENT = "status";

    /** 연결 수 제한으로 밀려났거나 받지 못한 연결에 닫기 전에 보낸다. 화면은 이 이벤트를 받으면 다시 연결하지 않는다 */
    static final String EVICTED_EVENT = "evicted";

    /** 아래 모든 값과 Run·Connection의 필드를 지킨다. 잡은 채로 화면에 보내지 않는다 */
    private final ReentrantLock lock = new ReentrantLock();
    /** 보낼 것이 생겼거나 연결을 닫아야 한다 */
    private final Condition changed = lock.newCondition();
    /** 보내는 스레드가 아직 끝나지 않은 연결. 오래된 순이다 */
    private final Deque<Connection> connections = new ArrayDeque<>();
    /** 마지막 수집 */
    private Run run = Run.idle();

    /** 수집 한 번의 로그와 상태 */
    private static final class Run {
        private final List<LogLine> lines = new ArrayList<>();
        /** 앞에서 버린 줄 수. lines의 i번째는 이 수집의 (droppedLines + i)번째 줄이다 */
        private int droppedLines;
        /** 수집을 시작하고 첫 상태가 오기 전에는 null */
        private AdminFeedsStatusResponse status;

        private static Run idle() {
            Run run = new Run();
            run.status = AdminFeedsStatusResponse.idle();
            return run;
        }

        private int lineCount() {
            return droppedLines + lines.size();
        }
    }

    /** 연결 하나. 연결할 때의 수집(run)만 보낸다 */
    private static final class Connection {
        private final SseEmitter emitter;
        private final Run run;
        private int sentLines;
        private AdminFeedsStatusResponse sentStatus;
        private boolean closed;
        private boolean evicted;

        private Connection(SseEmitter emitter, Run run) {
            this.emitter = emitter;
            this.run = run;
        }

        private boolean isOpen() {
            return !closed && !evicted;
        }

        private boolean hasNews() {
            return sentLines < run.lineCount() || sentStatus != run.status;
        }
    }

    /** 한 번에 보낼 것. status가 null이면 상태는 보내지 않는다. more면 보낼 로그가 더 남았다 */
    private record Batch(List<LogLine> lines, AdminFeedsStatusResponse status, boolean more) {

        private boolean isEmpty() {
            return lines.isEmpty() && status == null;
        }
    }

    @Override
    public void start() {
        lock.lock();
        try {
            run = new Run();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void pushStatus(AdminFeedsStatusResponse status) {
        lock.lock();
        try {
            run.status = status;
            changed.signalAll();
        } finally {
            lock.unlock();
        }
    }

    @Override
    public void pushLog(LogLine line) {
        lock.lock();
        try {
            if (run.lines.size() >= MAX_LOG_LINES) {
                run.lines.removeFirst();
                run.droppedLines++;
            }
            run.lines.add(line);
            changed.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /**
     * 밀려난 연결은 표시만 하고 그 연결의 스레드가 닫는다. 여기서 emitter.complete()를 부르면 안 된다.
     * complete()는 send()와 같은 잠금을 써서, 쓰기가 막힌 연결이면 새 연결까지 Tomcat 쓰기 제한 시간(기본 60초) 동안 멈춘다.
     */
    @Override
    public SseEmitter subscribe() {
        SseEmitter emitter = newEmitter();
        Connection connection = register(emitter);
        if (connection == null) {
            log.warn("피드 수집 SSE의 보내는 스레드가 {}개라 새 연결을 받지 않았습니다", MAX_THREADS);
            return refuse(emitter);
        }
        emitter.onCompletion(() -> close(connection));
        emitter.onTimeout(emitter::complete);
        emitter.onError(error -> close(connection));
        Thread.ofPlatform().name("feed-collect-sse").daemon(true).start(() -> send(connection));
        return emitter;
    }

    /**
     * 서버가 꺼지기 시작하면 모든 연결을 먼저 닫는다. 이유는 알림 SSE(SseNotificationPusher.closeAll)와 같다.
     * 화면이 마지막으로 받은 상태가 RUNNING이라 끊김으로 보고, 새 서버가 뜨면 다시 연결해 IDLE을 받는다.
     */
    @EventListener(ContextClosedEvent.class)
    public void closeAll() {
        lock.lock();
        try {
            connections.forEach(connection -> connection.closed = true);
            changed.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /** 연결을 목록에 넣고, 한도를 넘으면 가장 오래된 연결을 밀어낸다. 스레드가 이미 가득 찼으면 null */
    private Connection register(SseEmitter emitter) {
        lock.lock();
        try {
            if (connections.size() >= MAX_THREADS) {
                return null;
            }
            Connection connection = new Connection(emitter, run);
            connections.addLast(connection);
            List<Connection> open = connections.stream().filter(Connection::isOpen).toList();
            if (open.size() > MAX_CONNECTIONS) {
                open.getFirst().evicted = true;
                changed.signalAll();
            }
            return connection;
        } finally {
            lock.unlock();
        }
    }

    /** evicted만 보내고 닫는 응답. 아직 브라우저와 이어지기 전이라 Spring이 모아 두었다가 응답할 때 보내므로, 스레드가 필요 없다 */
    private static SseEmitter refuse(SseEmitter emitter) {
        try {
            emitter.send(SseEmitter.event().name(EVICTED_EVENT).data(""));
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
        emitter.complete();
        return emitter;
    }

    /** 새 연결의 emitter (테스트에서 바꾼다) */
    SseEmitter newEmitter() {
        return new SseEmitter(TIMEOUT.toMillis());
    }

    /** 보내는 스레드가 아직 끝나지 않은 연결 수 (테스트용) */
    int connectionCount() {
        lock.lock();
        try {
            return connections.size();
        } finally {
            lock.unlock();
        }
    }

    /** 연결이 끝났다고 표시한다. 목록에서는 보내는 스레드가 끝날 때 뺀다 */
    private void close(Connection connection) {
        lock.lock();
        try {
            connection.closed = true;
            changed.signalAll();
        } finally {
            lock.unlock();
        }
    }

    /** 연결 하나의 스레드. 끝난 상태를 보냈거나 연결이 닫힐 때까지 보낸다 */
    private void send(Connection connection) {
        try {
            boolean open = true;
            while (open) {
                open = sendNext(connection);
            }
            connection.emitter.complete();
        } catch (IOException | IllegalStateException e) {
            // 브라우저가 이미 닫았거나 끝난 연결. 정리만 하고 넘어간다
            log.debug("피드 수집 SSE 전송 실패, 연결 정리: {}", e.toString());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        } finally {
            remove(connection);
        }
    }

    private void remove(Connection connection) {
        lock.lock();
        try {
            connections.remove(connection);
        } finally {
            lock.unlock();
        }
    }

    /** 보낼 것을 기다렸다가 보낸다. 이 연결을 닫아야 하면 false */
    private boolean sendNext(Connection connection) throws IOException, InterruptedException {
        SseEmitter emitter = connection.emitter;
        Batch batch;
        lock.lockInterruptibly();
        try {
            long remaining = HEARTBEAT.toNanos();
            while (remaining > 0 && !connection.closed && !connection.evicted && !connection.hasNews()) {
                remaining = changed.awaitNanos(remaining);
            }
            if (connection.closed) {
                return false;
            }
            batch = connection.evicted ? null : take(connection);
        } finally {
            lock.unlock();
        }
        if (batch == null) {
            emitter.send(SseEmitter.event().name(EVICTED_EVENT).data(""));
            return false;
        }
        if (batch.isEmpty()) {
            emitter.send(SseEmitter.event().comment("ping"));
            return true;
        }
        if (!batch.lines().isEmpty()) {
            emitter.send(SseEmitter.event().name(LOG_EVENT).data(new AdminFeedsStatusResponse.Log(batch.lines())));
        }
        if (batch.status() != null) {
            emitter.send(SseEmitter.event().name(STATUS_EVENT).data(batch.status()));
            if (!batch.status().state().isActive()) {
                return false;
            }
        }
        if (!batch.more()) {
            Thread.sleep(SEND_INTERVAL);
        }
        return true;
    }

    /** 아직 보내지 않은 로그와 상태를 꺼낸다. 로그가 더 남았으면 상태는 로그를 다 보낸 뒤로 미룬다(끝난 상태를 보내면 닫으므로) */
    private static Batch take(Connection connection) {
        Run run = connection.run;
        int from = Math.max(connection.sentLines, run.droppedLines);
        int to = Math.min(run.lineCount(), from + MAX_LINES_PER_EVENT);
        List<LogLine> lines = List.copyOf(run.lines.subList(from - run.droppedLines, to - run.droppedLines));
        connection.sentLines = to;
        boolean more = to < run.lineCount();
        AdminFeedsStatusResponse status = null;
        if (!more && connection.sentStatus != run.status) {
            status = run.status;
            connection.sentStatus = status;
        }
        return new Batch(lines, status, more);
    }
}
