package com.trendizm.backend.feed.adapter.out.sse;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse.Log;
import com.trendizm.backend.feed.application.dto.AdminFeedsStatusResponse.LogLine;
import com.trendizm.backend.feed.domain.enums.FeedCollectJobState;
import com.trendizm.backend.feed.domain.enums.FeedCollectStage;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.locks.ReentrantLock;
import java.util.function.BooleanSupplier;
import java.util.stream.IntStream;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter.DataWithMediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@DisplayName("피드 수집 SSE")
@Timeout(20)
class SseFeedCollectPusherTest {

    private static final Instant AT = Instant.parse("2026-12-07T13:44:03Z");

    /** 다음에 여는 연결이 쓸 emitter */
    private RecordingEmitter next;

    private final SseFeedCollectPusher pusher = new SseFeedCollectPusher() {
        @Override
        SseEmitter newEmitter() {
            return next;
        }
    };

    @AfterEach
    void 연결_정리() {
        pusher.closeAll();
    }

    @Test
    @DisplayName("실행한 적이 없으면 IDLE 상태만 보내고 닫는다")
    void 실행_전() {
        RecordingEmitter emitter = subscribe();

        emitter.awaitCompleted();

        assertThat(emitter.events()).containsExactly("status IDLE");
        await(() -> pusher.connectionCount() == 0);
    }

    @Test
    @DisplayName("수집 중에 연결하면 지금까지의 로그와 상태를 먼저 보내고, 새 로그를 이어 보내고, 끝난 상태를 보낸 뒤 닫는다")
    void 수집_중_연결() {
        pusher.start();
        pusher.pushStatus(status(FeedCollectJobState.RUNNING));
        pusher.pushLog(line("첫째"));
        pusher.pushLog(line("둘째"));

        RecordingEmitter emitter = subscribe();
        emitter.awaitEvents(2);
        assertThat(emitter.events()).containsExactly("log 첫째,둘째", "status RUNNING");
        assertThat(emitter.completed()).isFalse();

        pusher.pushLog(line("셋째"));
        pusher.pushStatus(status(FeedCollectJobState.COMPLETED));
        emitter.awaitCompleted();
        assertThat(emitter.lines()).containsExactly("첫째", "둘째", "셋째");
        assertThat(emitter.events().getLast()).isEqualTo("status COMPLETED");
    }

    @Test
    @DisplayName("끝난 뒤 연결하면 마지막 수집의 로그와 상태를 보내고 닫는다. 새 수집을 시작하면 이전 로그는 보내지 않는다")
    void 끝난_뒤_연결() {
        pusher.start();
        pusher.pushLog(line("지난 로그"));
        pusher.pushStatus(status(FeedCollectJobState.FAILED));

        RecordingEmitter afterRun = subscribe();
        afterRun.awaitCompleted();
        assertThat(afterRun.events()).containsExactly("log 지난 로그", "status FAILED");

        pusher.start();
        pusher.pushStatus(status(FeedCollectJobState.RUNNING));
        RecordingEmitter nextRun = subscribe();
        nextRun.awaitEvents(1);
        assertThat(nextRun.events()).containsExactly("status RUNNING");
    }

    @Test
    @DisplayName("새 수집이 바로 시작돼도, 앞 수집을 보던 연결은 앞 수집의 끝난 상태까지 받고 닫힌다")
    void 이어서_시작() {
        pusher.start();
        pusher.pushStatus(status(FeedCollectJobState.RUNNING));
        RecordingEmitter emitter = subscribe();
        emitter.awaitEvents(1);

        pusher.pushLog(line("앞 수집"));
        pusher.pushStatus(status(FeedCollectJobState.COMPLETED));
        pusher.start();
        pusher.pushLog(line("새 수집"));
        pusher.pushStatus(status(FeedCollectJobState.RUNNING));

        emitter.awaitCompleted();
        assertThat(emitter.events()).containsExactly("status RUNNING", "log 앞 수집", "status COMPLETED");
    }

    @Test
    @DisplayName("로그가 많으면 나눠 보내고, 끝난 상태는 로그를 모두 보낸 뒤에 보낸다. 한도를 넘은 로그는 오래된 줄부터 버린다")
    void 긴_로그() {
        int total = SseFeedCollectPusher.MAX_LOG_LINES + 7;
        pusher.start();
        IntStream.range(0, total).forEach(i -> pusher.pushLog(line("줄" + i)));
        pusher.pushStatus(status(FeedCollectJobState.COMPLETED));

        RecordingEmitter emitter = subscribe();
        emitter.awaitCompleted();

        assertThat(emitter.lines()).hasSize(SseFeedCollectPusher.MAX_LOG_LINES);
        assertThat(emitter.lines().getFirst()).isEqualTo("줄7");
        assertThat(emitter.lines().getLast()).isEqualTo("줄" + (total - 1));
        assertThat(emitter.events())
                .hasSize(SseFeedCollectPusher.MAX_LOG_LINES / SseFeedCollectPusher.MAX_LINES_PER_EVENT + 1);
        assertThat(emitter.events().getLast()).isEqualTo("status COMPLETED");
    }

    @Test
    @DisplayName("화면이 느려 전송이 막혀 있어도 수집 쪽의 로그·상태 기록과 다른 화면은 기다리지 않는다")
    void 느린_화면() {
        pusher.start();
        pusher.pushStatus(status(FeedCollectJobState.RUNNING));
        RecordingEmitter slow = subscribeStuck();

        IntStream.range(0, 100).forEach(i -> pusher.pushLog(line("줄" + i)));
        pusher.pushStatus(status(FeedCollectJobState.COMPLETED));
        RecordingEmitter fast = subscribe();
        fast.awaitCompleted();
        assertThat(fast.lines()).hasSize(100);
        assertThat(slow.events()).isEmpty();

        slow.blocked.countDown();
        slow.awaitCompleted();
        assertThat(slow.lines()).hasSize(100);
        assertThat(slow.events().getLast()).isEqualTo("status COMPLETED");
    }

    @Test
    @DisplayName("연결이 한도를 넘으면 가장 오래된 연결에 evicted를 보내고 닫는다")
    void 연결_수_제한() {
        pusher.start();
        pusher.pushStatus(status(FeedCollectJobState.RUNNING));
        RecordingEmitter oldest = subscribe();
        List<RecordingEmitter> others = IntStream.range(0, SseFeedCollectPusher.MAX_CONNECTIONS)
                .mapToObj(i -> subscribe()).toList();

        oldest.awaitCompleted();
        assertThat(oldest.events().getLast()).isEqualTo("evicted ");
        await(() -> pusher.connectionCount() == SseFeedCollectPusher.MAX_CONNECTIONS);
        assertThat(others).noneMatch(RecordingEmitter::completed);
    }

    @Test
    @DisplayName("전송이 막힌 연결을 밀어내도 새 연결은 기다리지 않는다. 막힌 연결은 스레드가 끝날 때까지 연결 수에 센다")
    void 막힌_연결을_밀어냄() {
        pusher.start();
        pusher.pushStatus(status(FeedCollectJobState.RUNNING));
        RecordingEmitter stuck = subscribeStuck();
        List<RecordingEmitter> others = IntStream.range(0, SseFeedCollectPusher.MAX_CONNECTIONS)
                .mapToObj(i -> subscribe()).toList();

        others.forEach(emitter -> emitter.awaitEvents(1));
        assertThat(stuck.completed()).isFalse();
        assertThat(pusher.connectionCount()).isEqualTo(SseFeedCollectPusher.MAX_CONNECTIONS + 1);

        stuck.blocked.countDown();
        stuck.awaitCompleted();
        assertThat(stuck.events().getLast()).isEqualTo("evicted ");
        await(() -> pusher.connectionCount() == SseFeedCollectPusher.MAX_CONNECTIONS);
        assertThat(others).noneMatch(RecordingEmitter::completed);
    }

    @Test
    @DisplayName("막힌 연결이 쌓여 보내는 스레드가 한도에 닿으면, 새 연결은 evicted만 받고 닫힌다. 막힌 연결이 끝나면 다시 받는다")
    void 스레드_수_제한() {
        pusher.start();
        pusher.pushStatus(status(FeedCollectJobState.RUNNING));
        List<RecordingEmitter> stuck = IntStream.range(0, SseFeedCollectPusher.MAX_THREADS)
                .mapToObj(i -> subscribeStuck()).toList();

        RecordingEmitter refused = subscribe();
        assertThat(refused.completed()).isTrue();
        assertThat(refused.events()).containsExactly("evicted ");
        assertThat(pusher.connectionCount()).isEqualTo(SseFeedCollectPusher.MAX_THREADS);

        stuck.forEach(emitter -> emitter.blocked.countDown());
        await(() -> pusher.connectionCount() == SseFeedCollectPusher.MAX_CONNECTIONS);
        RecordingEmitter accepted = subscribe();
        accepted.awaitEvents(1);
        assertThat(accepted.events()).containsExactly("status RUNNING");
    }

    @Test
    @DisplayName("브라우저가 끊겨 전송이 실패하면 그 연결만 정리한다")
    void 끊긴_연결() {
        pusher.start();
        pusher.pushStatus(status(FeedCollectJobState.RUNNING));
        RecordingEmitter alive = subscribe();
        RecordingEmitter gone = new RecordingEmitter();
        gone.broken = true;
        next = gone;
        pusher.subscribe();

        await(() -> pusher.connectionCount() == 1);
        pusher.pushLog(line("계속"));
        await(() -> alive.lines().equals(List.of("계속")));
    }

    @Test
    @DisplayName("서버가 꺼지기 시작하면 수집 중이어도 연결을 모두 닫는다. 마지막 상태는 RUNNING이라 화면이 다시 연결한다")
    void 서버_종료() {
        pusher.start();
        pusher.pushStatus(status(FeedCollectJobState.RUNNING));
        RecordingEmitter emitter = subscribe();
        emitter.awaitEvents(1);

        pusher.closeAll();

        emitter.awaitCompleted();
        assertThat(emitter.events()).containsExactly("status RUNNING");
        await(() -> pusher.connectionCount() == 0);
    }

    private RecordingEmitter subscribe() {
        next = new RecordingEmitter();
        RecordingEmitter emitter = next;
        pusher.subscribe();
        return emitter;
    }

    /** 첫 전송에서 막힌 연결. blocked를 풀면 이어서 보낸다 */
    private RecordingEmitter subscribeStuck() {
        RecordingEmitter emitter = new RecordingEmitter();
        emitter.blocked = new CountDownLatch(1);
        next = emitter;
        pusher.subscribe();
        await(() -> emitter.waiting);
        return emitter;
    }

    private static LogLine line(String text) {
        return new LogLine(FeedCollectStage.ANALYZE, AT, text);
    }

    private static AdminFeedsStatusResponse status(FeedCollectJobState state) {
        return new AdminFeedsStatusResponse(state, AT, null, 0, 0, 0, 0, List.of(), 0, 0, 0, List.of(), null,
                0, 0, 0, 0, 0, 0, null, List.of(), List.of());
    }

    private static void await(BooleanSupplier condition) {
        long deadline = System.nanoTime() + Duration.ofSeconds(10).toNanos();
        while (!condition.getAsBoolean()) {
            assertThat(System.nanoTime()).as("10초 안에 조건을 만족하지 않았습니다").isLessThan(deadline);
            try {
                Thread.sleep(5);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }
    }

    /** 보낸 이벤트를 "이름 내용"으로 적어 둔다. 실제 SseEmitter처럼 send가 막혀 있는 동안에는 complete도 기다린다 */
    private static final class RecordingEmitter extends SseEmitter {
        private final ReentrantLock writeLock = new ReentrantLock();
        private final List<String> events = new ArrayList<>();
        private final List<String> lines = new ArrayList<>();
        private final CountDownLatch completed = new CountDownLatch(1);
        private volatile CountDownLatch blocked;
        private volatile boolean waiting;
        private volatile boolean broken;

        @Override
        public void send(SseEventBuilder builder) throws IOException {
            writeLock.lock();
            try {
                record(builder);
            } finally {
                writeLock.unlock();
            }
        }

        private void record(SseEventBuilder builder) throws IOException {
            if (broken) {
                throw new IOException("Broken pipe");
            }
            if (blocked != null) {
                waiting = true;
                try {
                    blocked.await();
                } catch (InterruptedException e) {
                    throw new IOException(e);
                }
            }
            String name = "";
            Object payload = "";
            for (DataWithMediaType part : builder.build()) {
                if (part.getData() instanceof String text) {
                    if (text.startsWith("event:")) {
                        name = text.substring("event:".length(), text.indexOf('\n'));
                    }
                } else {
                    payload = part.getData();
                }
            }
            synchronized (this) {
                switch (payload) {
                    case Log log -> {
                        List<String> texts = log.lines().stream().map(LogLine::text).toList();
                        lines.addAll(texts);
                        events.add(name + " " + String.join(",", texts));
                    }
                    case AdminFeedsStatusResponse status -> events.add(name + " " + status.state());
                    default -> events.add(name + " " + payload);
                }
            }
        }

        @Override
        public void complete() {
            try {
                // 기다리는 중에도 @Timeout이 테스트를 끝낼 수 있게 한다
                writeLock.lockInterruptibly();
            } catch (InterruptedException e) {
                throw new IllegalStateException(e);
            }
            try {
                completed.countDown();
            } finally {
                writeLock.unlock();
            }
        }

        private synchronized List<String> events() {
            return List.copyOf(events);
        }

        private synchronized List<String> lines() {
            return List.copyOf(lines);
        }

        private boolean completed() {
            return completed.getCount() == 0;
        }

        private void awaitEvents(int count) {
            await(() -> events().size() >= count);
        }

        private void awaitCompleted() {
            try {
                assertThat(completed.await(10, TimeUnit.SECONDS)).as("연결이 닫히지 않았습니다: " + events()).isTrue();
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new AssertionError(e);
            }
        }
    }
}
