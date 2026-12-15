package com.trendizm.backend.ranking.adapter.out.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;

import com.trendizm.backend.global.web.ImageType;
import com.trendizm.backend.global.web.SafeHttpClient;
import com.trendizm.backend.global.web.SafeHttpClient.Fetched;
import com.trendizm.backend.global.web.SafeHttpClient.Response;
import com.trendizm.backend.ranking.application.port.out.external.DownloadedThumbnail;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 외부 접속(SafeHttpClient)은 목으로 바꾼다. 실제 사이트에는 접속하지 않는다 */
class HttpThumbnailImageDownloaderTest {

    private static final String IMAGE = "https://cdn.example.com/a.jpg";
    private static final byte[] JPEG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, 0x00};

    private final SafeHttpClient httpClient = mock(SafeHttpClient.class);
    private final HttpThumbnailImageDownloader downloader = new HttpThumbnailImageDownloader(httpClient);

    @Test
    @DisplayName("Content-Type과 파일 앞부분이 모두 이미지면 받는다")
    void 이미지() {
        given(httpClient.fetch(eq(IMAGE), eq(ImageType.ACCEPT), anyInt())).willReturn(ok("image/jpeg", JPEG));

        Optional<DownloadedThumbnail> image = downloader.download(IMAGE);

        assertThat(image).isPresent();
        assertThat(image.get().type()).isEqualTo(ImageType.JPG);
        assertThat(image.get().content()).isEqualTo(JPEG);
    }

    @Test
    @DisplayName("HTML·SVG처럼 이미지가 아니거나, Content-Type과 내용이 다르거나, 받지 못하면 empty")
    void 이미지가_아님() {
        given(httpClient.fetch(eq("https://cdn.example.com/page"), anyString(), anyInt()))
                .willReturn(ok("text/html", "<html></html>".getBytes(StandardCharsets.UTF_8)));
        given(httpClient.fetch(eq("https://cdn.example.com/a.svg"), anyString(), anyInt()))
                .willReturn(ok("image/svg+xml", "<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8)));
        given(httpClient.fetch(eq("https://cdn.example.com/fake.jpg"), anyString(), anyInt()))
                .willReturn(ok("image/jpeg", "<html></html>".getBytes(StandardCharsets.UTF_8)));
        given(httpClient.fetch(eq("https://cdn.example.com/missing.jpg"), anyString(), anyInt()))
                .willReturn(new Response(404, null));

        assertThat(downloader.download("https://cdn.example.com/page")).isEmpty();
        assertThat(downloader.download("https://cdn.example.com/a.svg")).isEmpty();
        assertThat(downloader.download("https://cdn.example.com/fake.jpg")).isEmpty();
        assertThat(downloader.download("https://cdn.example.com/missing.jpg")).isEmpty();
    }

    @Test
    @DisplayName("요청 제한(429)도 받지 못한 것으로 보고 empty")
    void 요청_제한() {
        given(httpClient.fetch(eq(IMAGE), anyString(), anyInt())).willReturn(new Response(429, null));

        assertThat(downloader.download(IMAGE)).isEmpty();
    }

    private static Response ok(String contentType, byte[] body) {
        return new Response(200, new Fetched(URI.create(IMAGE), contentType, body));
    }
}
