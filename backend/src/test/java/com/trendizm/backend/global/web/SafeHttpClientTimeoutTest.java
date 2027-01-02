package com.trendizm.backend.global.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.sun.net.httpserver.HttpServer;
import com.trendizm.backend.global.web.SafeHttpClient.Response;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.Timeout;

/**
 * 본문 읽기·전체 시간 제한. 외부 사이트에는 접속하지 않고, 느린 스트림과 127.0.0.1의 HttpServer만 쓴다.
 * 주소 검사는 테스트용 생성자로 통과시킨다(127.0.0.1은 운영 검사에서 막힌다).
 */
@Timeout(10)
class SafeHttpClientTimeoutTest {

    @Test
    @DisplayName("본문을 아주 천천히 주는 스트림은 제한 시간 안에 끊기고 실패로 끝난다")
    void 느린_스트림() {
        SafeHttpClient client = client(Duration.ofMillis(200), Duration.ofMillis(500));
        long start = System.nanoTime();
        // 닫힌 스트림은 "closed"를 던지지만, 시간 초과면 로그로 구별되게 "본문 읽기 시간 초과"로 바꿔 던진다
        assertThatThrownBy(() -> client.readBody(slowStream(), 100, Duration.ofMillis(200)))
                .isInstanceOf(IOException.class)
                .hasMessage("본문 읽기 시간 초과");
        assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
    }

    @Test
    @DisplayName("정상 응답은 본문과 상태 200으로 받는다")
    void 정상_응답() throws Exception {
        withServer(server -> {
            server.createContext("/ok", exchange -> {
                byte[] body = "hello".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().add("Content-Type", "text/plain");
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            int port = server.getAddress().getPort();
            Response response = client(Duration.ofSeconds(2), Duration.ofSeconds(5))
                    .fetch("http://127.0.0.1:" + port + "/ok", "*/*", 100);
            assertThat(response.status()).isEqualTo(200);
            assertThat(response.fetched()).isNotNull();
            assertThat(response.fetched().body()).isEqualTo("hello".getBytes(StandardCharsets.UTF_8));
            assertThat(response.fetched().contentType()).contains("text/plain");
        });
    }

    @Test
    @DisplayName("헤더 뒤 본문을 1초에 1바이트씩 주면 짧은 제한 시간 안에 상태 0으로 끝난다")
    void 느린_본문() throws Exception {
        withServer(server -> {
            server.createContext("/slow", exchange -> {
                exchange.sendResponseHeaders(200, 0);
                try (OutputStream out = exchange.getResponseBody()) {
                    for (int i = 0; i < 30; i++) {
                        out.write('x');
                        out.flush();
                        Thread.sleep(1000);
                    }
                } catch (IOException | InterruptedException ignored) {
                    // 클라이언트가 스트림을 닫으면 쓰기가 끊긴다
                }
            });
            int port = server.getAddress().getPort();
            long start = System.nanoTime();
            Response response = client(Duration.ofMillis(400), Duration.ofSeconds(2))
                    .fetch("http://127.0.0.1:" + port + "/slow", "*/*", 100);
            assertThat(response.status()).isZero();
            assertThat(response.fetched()).isNull();
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        });
    }

    @Test
    @DisplayName("헤더만 보내고 본문을 전혀 보내지 않아도 다음 바이트를 기다리지 않고 제한 시간에 상태 0으로 끝난다")
    void 멈춘_본문() throws Exception {
        // 1초에 1바이트(느린_본문)는 다음 바이트가 오면 끝나서, 스트림을 닫아도 막힌 읽기가 깨지지 않는 경우를 잡지 못한다.
        // 본문을 30초 동안 하나도 보내지 않아, 타이머가 스트림을 닫는 것만으로 읽기가 끝나는지 본다.
        // 기준을 5초로 넉넉히 둔다(HttpClient 첫 준비 시간이 들어가 부하가 있으면 1초를 넘는다). 닫아도 안 끊기면 30초라 그래도 잡힌다
        withServer(server -> {
            server.createContext("/stall", exchange -> {
                exchange.sendResponseHeaders(200, 0);
                try {
                    Thread.sleep(30_000);
                } catch (InterruptedException ignored) {
                    Thread.currentThread().interrupt();
                }
                exchange.close();
            });
            int port = server.getAddress().getPort();
            long start = System.nanoTime();
            Response response = client(Duration.ofMillis(400), Duration.ofSeconds(5))
                    .fetch("http://127.0.0.1:" + port + "/stall", "*/*", 100);
            assertThat(response.status()).isZero();
            assertThat(response.fetched()).isNull();
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(5));
        });
    }

    @Test
    @DisplayName("본문이 maxBytes를 넘으면 상태만 남고 본문은 받지 않는다")
    void 크기_초과() throws Exception {
        withServer(server -> {
            server.createContext("/big", exchange -> {
                byte[] body = "0123456789".getBytes(StandardCharsets.UTF_8);
                exchange.sendResponseHeaders(200, body.length);
                try (OutputStream out = exchange.getResponseBody()) {
                    out.write(body);
                }
            });
            int port = server.getAddress().getPort();
            Response response = client(Duration.ofSeconds(2), Duration.ofSeconds(5))
                    .fetch("http://127.0.0.1:" + port + "/big", "*/*", 4);
            assertThat(response.status()).isEqualTo(200);
            assertThat(response.fetched()).isNull();
        });
    }

    @Test
    @DisplayName("리다이렉트가 이어져 전체 한도를 넘으면 끝까지 따라가지 않고 상태 0으로 끝난다")
    void 리다이렉트_전체_한도() throws Exception {
        AtomicInteger hits = new AtomicInteger();
        withServer(server -> {
            server.createContext("/hop", exchange -> {
                hits.incrementAndGet();
                try {
                    Thread.sleep(300);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
                exchange.getResponseHeaders().add("Location", "/hop");
                exchange.sendResponseHeaders(302, -1);
                exchange.close();
            });
            int port = server.getAddress().getPort();
            long start = System.nanoTime();
            Response response = client(Duration.ofMillis(400), Duration.ofMillis(700))
                    .fetch("http://127.0.0.1:" + port + "/hop", "*/*", 100);
            assertThat(response.status()).isZero();
            assertThat(response.fetched()).isNull();
            assertThat(hits.get()).isBetween(2, 3);
            assertThat(Duration.ofNanos(System.nanoTime() - start)).isLessThan(Duration.ofSeconds(2));
        });
    }

    @Test
    @DisplayName("redirectLocation은 한 번만 요청해 3xx의 Location을 절대 주소로 주고, 따라가지 않는다. 3xx가 아니거나 허용하지 않는 주소면 empty")
    void 리다이렉트_주소() throws Exception {
        AtomicInteger targetHits = new AtomicInteger();
        withServer(server -> {
            server.createContext("/moved", exchange -> {
                exchange.getResponseHeaders().add("Location", "https://gall.dcinside.com/board/view/?id=extra&no=1");
                exchange.sendResponseHeaders(301, -1);
                exchange.close();
            });
            server.createContext("/relative", exchange -> {
                exchange.getResponseHeaders().add("Location", "/target?id=1");
                exchange.sendResponseHeaders(302, -1);
                exchange.close();
            });
            server.createContext("/target", exchange -> {
                targetHits.incrementAndGet();
                exchange.sendResponseHeaders(200, -1);
                exchange.close();
            });
            server.createContext("/no-location", exchange -> {
                exchange.sendResponseHeaders(301, -1);
                exchange.close();
            });
            String base = "http://127.0.0.1:" + server.getAddress().getPort();
            SafeHttpClient client = client(Duration.ofSeconds(2), Duration.ofSeconds(5));

            assertThat(client.redirectLocation(base + "/moved"))
                    .contains(URI.create("https://gall.dcinside.com/board/view/?id=extra&no=1"));
            assertThat(client.redirectLocation(base + "/relative")).contains(URI.create(base + "/target?id=1"));
            assertThat(targetHits).hasValue(0);
            assertThat(client.redirectLocation(base + "/target")).isEmpty();
            assertThat(client.redirectLocation(base + "/no-location")).isEmpty();
            assertThat(new SafeHttpClient(uri -> false, Duration.ofSeconds(2), Duration.ofSeconds(5))
                    .redirectLocation(base + "/moved")).isEmpty();
            assertThat(client.redirectLocation("주소 아님")).isEmpty();
        });
    }

    private static SafeHttpClient client(Duration requestTimeout, Duration totalTimeout) {
        return new SafeHttpClient(uri -> true, requestTimeout, totalTimeout);
    }

    /** 한 바이트를 주려면 30초를 기다리는 스트림. close하면 바로 끊긴다 */
    private static InputStream slowStream() {
        return new InputStream() {
            private volatile boolean closed;

            @Override
            public int read() throws IOException {
                long deadline = System.nanoTime() + Duration.ofSeconds(30).toNanos();
                while (!closed && System.nanoTime() < deadline) {
                    try {
                        Thread.sleep(20);
                    } catch (InterruptedException e) {
                        Thread.currentThread().interrupt();
                        throw new IOException(e);
                    }
                }
                if (closed) {
                    throw new IOException("closed");
                }
                return 'a';
            }

            @Override
            public void close() {
                closed = true;
            }
        };
    }

    private static void withServer(ServerWork work) throws Exception {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.setExecutor(Executors.newCachedThreadPool(runnable -> {
            Thread thread = new Thread(runnable, "safe-http-test");
            thread.setDaemon(true);
            return thread;
        }));
        server.start();
        try {
            work.run(server);
        } finally {
            server.stop(0);
        }
    }

    @FunctionalInterface
    private interface ServerWork {
        void run(HttpServer server) throws Exception;
    }
}
