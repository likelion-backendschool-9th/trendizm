package com.trendizm.backend.global.web;

import java.io.IOException;
import java.io.InputStream;
import java.net.Inet4Address;
import java.net.Inet6Address;
import java.net.InetAddress;
import java.net.URI;
import java.net.UnknownHostException;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.Optional;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Predicate;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * 외부 주소(사용자가 넣은 출처, 수집한 게시물 주소 등)에 서버가 접속할 때 쓴다. 다음을 지킨다.
 * - http·https, 기본 포트(80·443)만. 주소의 호스트가 내부망(사설·루프백·링크 로컬 등)으로 풀리면 접속하지 않는다.
 *   Docker 안에서는 backend·postgres·redis 같은 컨테이너 이름도 사설 IP로 풀려서 함께 막힌다.
 * - 리다이렉트는 자동으로 따라가지 않고, 최대 MAX_REDIRECTS번까지 새 주소를 같은 규칙으로 다시 검사한 뒤 따라간다.
 * - 시간: 한 번의 요청(연결·헤더)은 TIMEOUT(5초)을 넘지 않는다. 본문 읽기에도 같은 한도를 걸어, 시간이 지나면 스트림을 닫고 읽기를 끊는다.
 *   리다이렉트까지 포함한 전체는 TOTAL_TIMEOUT(15초)이다. 따라갈 때마다 남은 시간으로 요청 시간과 본문 시간을 줄이고, 한 번에 TIMEOUT을 넘기지 않는다.
 *   남은 시간이 없으면 접속하지 않는다. 본문 타이머는 요청마다 스레드를 만들지 않고, 클래스의 데몬 스레드 하나(TIMER)를 같이 쓴다.
 * - 크기(부르는 쪽이 정한 maxBytes)를 제한한다.
 * 실패하면 예외 대신 empty·상태 0을 준다. 여러 스레드에서 함께 써도 된다(HttpClient는 스레드에 안전하다).
 * 한계: 검사할 때와 실제 접속할 때 DNS를 따로 조회해서, 그 사이 응답을 바꾸는 공격(DNS 리바인딩)은 막지 못한다.
 * 시연용 범위라 받아들였다. 운영한다면 내부망으로 나가는 길이 막힌 별도 네트워크에서 실행한다.
 * 쓰는 곳: 밈 문서 썸네일(lookup HttpWebImageClient), 순위 관련 링크 썸네일(ranking HttpThumbnailImageDownloader),
 * 밈 출처 게시판 이름(lookup HttpWebPageTitleClient), 출처 글의 리다이렉트 주소(lookup HttpWebRedirectClient)
 */
@Slf4j
@Component
public class SafeHttpClient {

    static final Duration TIMEOUT = Duration.ofSeconds(5);
    /** 리다이렉트를 따라가는 것까지 포함한 한 번의 get·fetch 전체 한도 */
    static final Duration TOTAL_TIMEOUT = Duration.ofSeconds(15);
    static final int MAX_REDIRECTS = 3;
    /** 이보다 짧게 남은 시간은 요청 timeout으로 쓸 수 없어 접속하지 않는다 */
    private static final Duration MIN_LIMIT = Duration.ofMillis(1);
    /** 크롤러인 척하지 않고 우리 서비스 이름을 밝힌다 */
    private static final String USER_AGENT = "Mozilla/5.0 (compatible; trendizm-thumbnail/1.0)";
    /** HTML을 먼저 달라고 하되 다른 형식도 받는다고 밝힌다. 목록에 없는 형식을 406으로 거절하는 사이트가 있다(예: 보배드림) */
    private static final String HTML_ACCEPT = "text/html,application/xhtml+xml,*/*;q=0.8";
    /**
     * 본문 읽기 시간 제한. 요청마다 스레드를 만들지 않으려고 클래스에 데몬 스레드를 하나만 둔다.
     * 정상으로 끝나 취소한 타이머는 바로 대기열에서 뺀다(기본값은 원래 예약 시각까지 남겨 두어, 연달아 받으면 쌓인다)
     */
    private static final ScheduledThreadPoolExecutor TIMER = createTimer();

    private static ScheduledThreadPoolExecutor createTimer() {
        ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1, runnable -> {
            Thread thread = new Thread(runnable, "safe-http-body-timeout");
            thread.setDaemon(true);
            return thread;
        });
        timer.setRemoveOnCancelPolicy(true);
        return timer;
    }

    private final HttpClient client;
    private final Predicate<URI> allowed;
    /** 한 번의 요청(연결·헤더)과 본문 읽기에 각각 적용하는 한도. 한 번에 이 값을 넘기지 않는다 */
    private final Duration requestTimeout;
    private final Duration totalTimeout;

    @Autowired
    public SafeHttpClient() {
        this(SafeHttpClient::isAllowed, TIMEOUT, TOTAL_TIMEOUT);
    }

    /**
     * 테스트에서만 주소 검사와 제한 시간을 바꾼다. 기본은 isAllowed, TIMEOUT, TOTAL_TIMEOUT이다.
     * 운영 코드는 이 생성자를 쓰지 않고 인자 없는 생성자만 쓴다.
     */
    SafeHttpClient(Predicate<URI> allowed, Duration requestTimeout, Duration totalTimeout) {
        this.allowed = allowed;
        this.requestTimeout = requestTimeout;
        this.totalTimeout = totalTimeout;
        this.client = HttpClient.newBuilder()
                .connectTimeout(requestTimeout)
                .followRedirects(HttpClient.Redirect.NEVER)
                .build();
    }

    /** 받은 응답. uri는 리다이렉트를 따라간 뒤의 최종 주소다(페이지 안의 상대 주소를 이 기준으로 푼다) */
    public record Fetched(URI uri, String contentType, byte[] body) {
    }

    /** 받은 HTML 페이지. uri는 리다이렉트를 따라간 뒤의 최종 주소다 */
    public record HtmlPage(URI uri, String html) {
    }

    /**
     * HTML 요청 결과. status는 마지막 응답의 HTTP 상태 코드이고, 접속하지 못했으면(허용하지 않는 주소, 접속 실패) 0이다.
     * page는 200이고 HTML이며 크기 제한 안이면 있고, 아니면 null이다. 요청 제한(429)처럼 상태 코드로 판단할 때 쓴다
     */
    public record HtmlResponse(int status, HtmlPage page) {

        public static final int TOO_MANY_REQUESTS = 429;

        public boolean tooManyRequests() {
            return status == TOO_MANY_REQUESTS;
        }
    }

    /**
     * 요청 결과. status는 마지막 응답의 HTTP 상태 코드이고, 접속하지 못했으면(허용하지 않는 주소, 접속 실패) 0이다.
     * fetched는 200이고 크기 제한 안이면 있고, 아니면 null이다
     */
    public record Response(int status, Fetched fetched) {

        static final Response NOT_CONNECTED = new Response(0, null);

        public boolean tooManyRequests() {
            return status == HtmlResponse.TOO_MANY_REQUESTS;
        }
    }

    /** 200 응답의 본문. 허용하지 않는 주소, 200이 아닌 응답, maxBytes를 넘는 본문, 접속 실패면 empty */
    public Optional<Fetched> get(String url, String accept, int maxBytes) {
        return Optional.ofNullable(send(url, accept, maxBytes).fetched());
    }

    /** get과 같지만 상태 코드도 함께 준다. 요청 제한(429)처럼 상태 코드로 판단할 때 쓴다 */
    public Response fetch(String url, String accept, int maxBytes) {
        return send(url, accept, maxBytes);
    }

    /** HTML 페이지를 상태 코드와 함께 받는다. Content-Type이 HTML이 아니면 page는 null이다 */
    public HtmlResponse fetchHtml(String url, int maxBytes) {
        Response response = send(url, HTML_ACCEPT, maxBytes);
        Fetched page = response.fetched();
        boolean html = page != null && page.contentType() != null
                && page.contentType().toLowerCase(Locale.ROOT).contains("html");
        return new HtmlResponse(response.status(),
                html ? new HtmlPage(page.uri(), new String(page.body(), StandardCharsets.UTF_8)) : null);
    }

    private Response send(String url, String accept, int maxBytes) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            return Response.NOT_CONNECTED;
        }
        Instant deadline = Instant.now().plus(totalTimeout);
        try {
            for (int redirects = 0; redirects <= MAX_REDIRECTS; redirects++) {
                if (!allowed.test(uri)) {
                    log.info("외부 접속 거부 {}", uri);
                    return Response.NOT_CONNECTED;
                }
                Duration limit = limitFor(deadline);
                if (limit == null) {
                    return Response.NOT_CONNECTED;
                }
                HttpRequest request = HttpRequest.newBuilder(uri)
                        .timeout(limit)
                        .header("User-Agent", USER_AGENT)
                        .header("Accept", accept)
                        .GET()
                        .build();
                HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
                try (InputStream body = response.body()) {
                    int status = response.statusCode();
                    Optional<String> location = response.headers().firstValue("Location");
                    if (status >= 300 && status < 400 && location.isPresent()) {
                        uri = uri.resolve(location.get());
                        continue;
                    }
                    if (status != 200) {
                        return new Response(status, null);
                    }
                    Duration bodyLimit = limitFor(deadline);
                    if (bodyLimit == null) {
                        return Response.NOT_CONNECTED;
                    }
                    byte[] bytes = readBody(body, maxBytes, bodyLimit);
                    if (bytes.length > maxBytes) {
                        return new Response(status, null);
                    }
                    return new Response(status,
                            new Fetched(uri, response.headers().firstValue("Content-Type").orElse(null), bytes));
                }
            }
            return Response.NOT_CONNECTED;
        } catch (IOException | IllegalArgumentException e) {
            log.info("외부 접속 실패 {}: {}", uri, e.toString());
            return Response.NOT_CONNECTED;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Response.NOT_CONNECTED;
        }
    }

    /**
     * 본문을 최대 maxBytes + 1바이트까지 읽는다. limit이 지나면 스트림을 닫아 읽기를 끊고 IOException을 던진다.
     * 호출한 쪽(send)은 그 예외를 받아 상태 0으로 끝낸다. 테스트가 느린 스트림으로 직접 부른다.
     */
    byte[] readBody(InputStream body, int maxBytes, Duration limit) throws IOException {
        if (limit.compareTo(MIN_LIMIT) < 0) {
            closeQuietly(body);
            throw new IOException("본문 읽기 시간 초과");
        }
        AtomicBoolean timedOut = new AtomicBoolean();
        ScheduledFuture<?> timer = TIMER.schedule(() -> {
            timedOut.set(true);
            closeQuietly(body);
        }, limit.toMillis(), TimeUnit.MILLISECONDS);
        // 시간 초과로 스트림을 닫으면 JDK가 IOException(closed)을 던지거나 EOF처럼 끝난다. 어느 쪽이든
        // "본문 읽기 시간 초과"로 바꿔 던져, 로그(send의 "외부 접속 실패")만 보고 시간 초과인지 알 수 있게 한다
        try {
            byte[] bytes = body.readNBytes(maxBytes + 1);
            if (!timedOut.get()) {
                return bytes;
            }
        } catch (IOException e) {
            if (!timedOut.get()) {
                throw e;
            }
        } finally {
            timer.cancel(false);
        }
        throw new IOException("본문 읽기 시간 초과");
    }

    /** 지금 시각부터 deadline까지 남은 시간. 한 번의 요청 한도(requestTimeout)를 넘기지 않는다. 남은 시간이 없으면 null */
    private Duration limitFor(Instant deadline) {
        Duration remaining = Duration.between(Instant.now(), deadline);
        if (remaining.compareTo(MIN_LIMIT) < 0) {
            return null;
        }
        return remaining.compareTo(requestTimeout) < 0 ? remaining : requestTimeout;
    }

    private static void closeQuietly(InputStream body) {
        try {
            body.close();
        } catch (IOException ignored) {
            // 이미 닫혔거나 닫는 중이면 읽기 쪽이 예외로 끝난다
        }
    }

    /**
     * 주소에 한 번만 요청해, 3xx 응답의 Location을 절대 주소로 준다. 리다이렉트는 따라가지 않는다(받은 주소에 접속하지 않는다).
     * 3xx가 아니거나 Location이 없거나, 허용하지 않는 주소·접속 실패면 empty.
     * 돌려준 주소는 상대 서버가 정한 값이라, 부르는 쪽이 모양을 검사한 뒤에만 쓴다. 접속할 때는 다시 이 클래스로 한다.
     * HEAD를 받지 않는 서버가 있어 GET을 보내고, 본문은 읽지 않고 닫는다. 시간 한도는 한 번의 요청(requestTimeout)이다.
     */
    public Optional<URI> redirectLocation(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException e) {
            return Optional.empty();
        }
        if (!allowed.test(uri)) {
            log.info("외부 접속 거부 {}", uri);
            return Optional.empty();
        }
        try {
            HttpRequest request = HttpRequest.newBuilder(uri)
                    .timeout(requestTimeout)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", HTML_ACCEPT)
                    .GET()
                    .build();
            HttpResponse<InputStream> response = client.send(request, HttpResponse.BodyHandlers.ofInputStream());
            try (InputStream ignored = response.body()) {
                int status = response.statusCode();
                Optional<String> location = response.headers().firstValue("Location");
                if (status < 300 || status >= 400 || location.isEmpty()) {
                    return Optional.empty();
                }
                return Optional.of(uri.resolve(location.get()));
            }
        } catch (IOException | IllegalArgumentException e) {
            log.info("외부 접속 실패 {}: {}", uri, e.toString());
            return Optional.empty();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return Optional.empty();
        }
    }

    /** HTML 페이지를 UTF-8로 읽는다. Content-Type이 HTML이 아니면 empty. 나머지는 get과 같다 */
    public Optional<HtmlPage> getHtml(String url, int maxBytes) {
        return Optional.ofNullable(fetchHtml(url, maxBytes).page());
    }

    /** http·https, 기본 포트이고, 호스트가 풀리는 주소가 모두 공인 주소여야 한다 */
    static boolean isAllowed(URI uri) {
        String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
        if (!scheme.equals("http") && !scheme.equals("https")) {
            return false;
        }
        int port = uri.getPort();
        if (port != -1 && port != 80 && port != 443) {
            return false;
        }
        String host = uri.getHost();
        if (host == null || host.isBlank()) {
            return false;
        }
        try {
            InetAddress[] addresses = InetAddress.getAllByName(host);
            for (InetAddress address : addresses) {
                if (!isPublic(address)) {
                    return false;
                }
            }
            return addresses.length > 0;
        } catch (UnknownHostException e) {
            return false;
        }
    }

    /** 사설(10/8, 172.16/12, 192.168/16)·루프백·링크 로컬(169.254/16, 클라우드 메타데이터 포함)·0.0.0.0/8·CGNAT(100.64/10)·IPv6 ULA(fc00::/7)가 아니면 공인 주소로 본다 */
    static boolean isPublic(InetAddress address) {
        if (address.isAnyLocalAddress() || address.isLoopbackAddress() || address.isLinkLocalAddress()
                || address.isSiteLocalAddress() || address.isMulticastAddress()) {
            return false;
        }
        byte[] bytes = address.getAddress();
        if (address instanceof Inet4Address) {
            int first = bytes[0] & 0xFF;
            int second = bytes[1] & 0xFF;
            return first != 0 && !(first == 100 && second >= 64 && second <= 127);
        }
        if (address instanceof Inet6Address) {
            return (bytes[0] & 0xFE) != 0xFC;
        }
        return false;
    }
}
