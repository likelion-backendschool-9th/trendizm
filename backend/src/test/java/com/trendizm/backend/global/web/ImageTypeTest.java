package com.trendizm.backend.global.web;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ImageTypeTest {

    static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10};
    static final byte[] PNG = {(byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0};
    static final byte[] WEBP = {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'E', 'B', 'P', 'V', 'P'};
    static final byte[] GIF = "GIF89a".getBytes(StandardCharsets.US_ASCII);
    static final byte[] HTML = "<html><script>alert(1)</script>".getBytes(StandardCharsets.UTF_8);
    static final byte[] SVG = "<svg onload=alert(1)>".getBytes(StandardCharsets.UTF_8);

    @Test
    @DisplayName("Content-Type과 파일 앞부분이 모두 맞으면 그 형식이다. Content-Type은 대소문자·charset과 관계없다")
    void 형식_확인() {
        assertThat(ImageType.detect("image/jpeg", JPG)).contains(ImageType.JPG);
        assertThat(ImageType.detect("Image/PNG; charset=binary", PNG)).contains(ImageType.PNG);
        assertThat(ImageType.detect("image/webp", WEBP)).contains(ImageType.WEBP);
        assertThat(ImageType.detect("image/gif", GIF)).contains(ImageType.GIF);
    }

    @Test
    @DisplayName("SVG·HTML 같은 형식은 받지 않는다")
    void 허용하지_않는_형식() {
        assertThat(ImageType.detect("image/svg+xml", SVG)).isEmpty();
        assertThat(ImageType.detect("text/html", HTML)).isEmpty();
    }

    @Test
    @DisplayName("Content-Type과 파일 앞부분이 다르면 받지 않는다. 이미지라고 보낸 HTML도 받지 않는다")
    void Content_Type과_내용이_다름() {
        assertThat(ImageType.detect("image/jpeg", HTML)).isEmpty();
        assertThat(ImageType.detect("image/png", JPG)).isEmpty();
        assertThat(ImageType.detect("image/jpeg", PNG)).isEmpty();
    }

    @Test
    @DisplayName("Content-Type이나 내용이 없으면 받지 않는다")
    void 값이_없음() {
        assertThat(ImageType.detect(null, JPG)).isEmpty();
        assertThat(ImageType.detect("image/jpeg", null)).isEmpty();
        assertThat(ImageType.detect("image/jpeg", new byte[0])).isEmpty();
    }

    @Test
    @DisplayName("파일 앞부분(매직 넘버)이 형식과 맞아야 한다. 짧게 잘린 내용은 맞지 않는다")
    void 매직_넘버() {
        assertThat(ImageType.JPG.matches(JPG)).isTrue();
        assertThat(ImageType.PNG.matches(PNG)).isTrue();
        assertThat(ImageType.WEBP.matches(WEBP)).isTrue();
        assertThat(ImageType.GIF.matches(GIF)).isTrue();

        assertThat(ImageType.PNG.matches(JPG)).isFalse();
        assertThat(ImageType.JPG.matches(HTML)).isFalse();
        assertThat(ImageType.GIF.matches(SVG)).isFalse();
        assertThat(ImageType.JPG.matches(new byte[] {(byte) 0xFF, (byte) 0xD8})).isFalse();
        assertThat(ImageType.JPG.matches(new byte[0])).isFalse();
    }

    @Test
    @DisplayName("WEBP는 앞의 RIFF와 8번째 바이트부터의 WEBP가 모두 있어야 한다(같은 RIFF 형식인 WAV 등은 아니다)")
    void WEBP() {
        assertThat(ImageType.WEBP.matches(new byte[] {'R', 'I', 'F', 'F'})).isFalse();
        assertThat(ImageType.WEBP.matches(new byte[] {'R', 'I', 'F', 'F', 0, 0, 0, 0, 'W', 'A', 'V', 'E'})).isFalse();
    }

    @Test
    @DisplayName("확장자로 찾는다. 허용하지 않는 확장자는 없다")
    void 확장자() {
        assertThat(ImageType.fromExtension("jpg")).contains(ImageType.JPG);
        assertThat(ImageType.fromExtension("webp")).contains(ImageType.WEBP);
        assertThat(ImageType.fromExtension("svg")).isEmpty();
        assertThat(ImageType.fromExtension("jpeg")).isEmpty();
    }

    @Test
    @DisplayName("이미지를 받을 때 보내는 Accept에 허용한 형식이 모두 들어 있다(형식을 추가할 때 빠뜨리지 않게)")
    void Accept() {
        for (ImageType type : ImageType.values()) {
            assertThat(ImageType.ACCEPT).as(type.name()).contains(type.contentType());
        }
    }
}
