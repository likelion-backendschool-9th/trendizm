package com.trendizm.backend.ranking.adapter.out.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.entry;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.trendizm.backend.ranking.domain.enums.Platform;
import java.io.IOException;
import java.io.OutputStream;
import java.net.URISyntaxException;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

/**
 * 가짜 파이프라인(src/test/resources/pipelines/ranking/{instagram,youtube}/{플랫폼}_ranking_links_snapshots.py)을 실제 python3로 실행한다.
 * src/test/resources/pipelines가 Python 폴더(trendizm.python.pipeline.dir) 자리다. 이름을 python으로 하지 않는 것은
 * 예전 .gitignore 규칙(python/)이 어느 깊이의 python 폴더든 빼서 커밋되지 않았기 때문이다(지금은 루트 /python만 뺀다).
 * 폴더는 실제 파이프라인 폴더(python/ranking)처럼 플랫폼 slug 아래에 파일을 둔다.
 * 외부 API에는 접속하지 않는다. 가짜 파이프라인은 첫 주소에 따라 동작이 바뀐다(파일 설명 참고).
 * python3가 없으면 Python을 실행하는 테스트는 건너뛴다. CI는 .github/scripts/backend-test.sh에서 python3를 설치한다.
 */
class PythonLinkThumbnailPipelineTest {

    private static final String PIPELINE = "instagram_ranking_links_snapshots.py";
    private static final String POST = "https://www.instagram.com/p/A1/";
    private static final String VIDEO = "https://www.youtube.com/watch?v=abc_-1";
    /** 테스트용 가짜 키. 플랫폼마다 다른 값을 넘기는지 확인한다 */
    private static final String KEY = "test-platform-key";
    private static final String YOUTUBE_KEY = "test-youtube-key";
    private static final Path FAKE_DIRECTORY = fakeDirectory();
    private static final boolean PYTHON_AVAILABLE = pythonAvailable();

    @TempDir
    Path tempDir;

    @Test
    @DisplayName("주소를 표준 입력으로 넘기고, 표준 출력의 imageUrls에서 요청한 주소의 이미지 주소만 쓴다")
    void 결과() {
        requirePython();

        Map<String, String> result = pipeline(Duration.ofSeconds(30))
                .findImageUrls(Platform.instagram, List.of(POST, "https://www.instagram.com/p/missing/"));

        // missing은 결과에 없고, 가짜 파이프라인이 더 넣은 요청하지 않은 주소는 쓰지 않는다
        assertThat(result).containsExactly(entry(POST, POST + "#image"));
    }

    @Test
    @DisplayName("플랫폼의 키 설정(Platform.getSnapshotKey())을 같은 이름의 환경 변수로 그 플랫폼의 Python에 넘긴다")
    void 키를_넘긴다() {
        requirePython();
        PythonLinkThumbnailPipeline pipeline = pipeline(Duration.ofSeconds(30));

        assertThat(pipeline.findImageUrls(Platform.instagram, List.of("https://fake/key")))
                .containsExactly(entry("https://fake/key", KEY));
        // 가짜 YouTube 파이프라인은 주소마다 받은 PLATFORM_YOUTUBE_DATA_API_KEY 값을 낸다
        assertThat(pipeline.findImageUrls(Platform.youtube, List.of(VIDEO)))
                .containsExactly(entry(VIDEO, YOUTUBE_KEY));
    }

    @Test
    @DisplayName("그 플랫폼의 키 설정이 비어 있으면 Python을 실행하지 않고, 그 이유로 예외. 다른 플랫폼은 그대로 실행한다")
    void 키가_없으면_실행하지_않음() {
        PythonLinkThumbnailPipeline pipeline = new PythonLinkThumbnailPipeline(FAKE_DIRECTORY.toString(), "python3",
                Duration.ofSeconds(30), new MockEnvironment().withProperty("RANKING_PLATFORM_KEY", " "));

        assertThatThrownBy(() -> pipeline.findImageUrls(Platform.instagram, List.of(POST)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("RANKING_PLATFORM_KEY가 설정되지 않았습니다");
        assertThatThrownBy(() -> pipeline.findImageUrls(Platform.youtube, List.of(VIDEO)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PLATFORM_YOUTUBE_DATA_API_KEY가 설정되지 않았습니다");
    }

    @Test
    @DisplayName("표준 오류에 파이프 버퍼보다 많이 써도 멈추지 않는다(표준 출력과 함께 읽는다)")
    void 표준_오류가_많아도_끝남() {
        requirePython();

        assertThat(pipeline(Duration.ofSeconds(30)).findImageUrls(Platform.instagram, List.of("https://fake/noisy", POST)))
                .containsExactly(entry(POST, POST + "#image"));
    }

    @Test
    @DisplayName("종료 코드가 0이 아니면 예외")
    void 종료_코드() {
        requirePython();

        assertThatThrownBy(() -> pipeline(Duration.ofSeconds(30)).findImageUrls(Platform.instagram, List.of("https://fake/exit")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("종료 코드 3");
    }

    @Test
    @DisplayName("결과가 JSON이 아니면 예외")
    void 잘못된_결과() {
        requirePython();

        assertThatThrownBy(() -> pipeline(Duration.ofSeconds(30)).findImageUrls(Platform.instagram, List.of("https://fake/garbage")))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("JSON");
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Windows의 destroy()는 신호 없이 바로 끝낸다")
    @DisplayName("시간 제한을 넘기면 SIGTERM을 먼저 보내 Python이 정리(외부 API로 시작한 실행 중단)할 수 있게 하고 예외")
    void 시간_초과() {
        requirePython();
        Path marker = tempDir.resolve("terminated");

        assertThatThrownBy(() -> pipeline(Duration.ofSeconds(2))
                .findImageUrls(Platform.instagram, List.of("https://fake/sleep", marker.toString())))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("끝나지 않아");
        // 가짜 파이프라인의 SIGTERM 처리기가 만든 파일. 강제 종료(SIGKILL)였다면 없다
        assertThat(marker).exists();
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Windows의 destroy()는 신호 없이 바로 끝낸다")
    @DisplayName("작업 스레드가 인터럽트되면(서버 종료) SIGTERM으로 멈추고, 인터럽트 표시를 남긴 채 예외")
    void 인터럽트() throws InterruptedException {
        requirePython();
        Path marker = tempDir.resolve("terminated");
        PythonLinkThumbnailPipeline pipeline = pipeline(Duration.ofMinutes(1));
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        AtomicBoolean interrupted = new AtomicBoolean();

        Thread worker = Thread.ofPlatform().start(() -> {
            try {
                pipeline.findImageUrls(Platform.instagram, List.of("https://fake/sleep", marker.toString()));
            } catch (Throwable e) {
                thrown.set(e);
            }
            interrupted.set(Thread.currentThread().isInterrupted());
        });
        Thread.sleep(1_000); // Python이 SIGTERM 처리기를 걸 시간
        worker.interrupt();
        worker.join(Duration.ofSeconds(10));

        assertThat(worker.isAlive()).isFalse();
        assertThat(thrown.get()).isInstanceOf(IllegalStateException.class);
        assertThat(interrupted).isTrue();
        assertThat(marker).exists();
    }

    @Test
    @DisplayName("주소 목록이 비면 실행하지 않는다")
    void 빈_목록() {
        assertThat(pipeline(Duration.ofSeconds(30)).findImageUrls(Platform.instagram, List.of())).isEmpty();
    }

    @Test
    @DisplayName("파일은 {Python 폴더}/ranking/{플랫폼 slug}/{getSnapshotPipeline()}이고, 파이프라인이 없는 플랫폼이면 IllegalArgumentException")
    void 파일_위치() {
        PythonLinkThumbnailPipeline pipeline = pipeline(Duration.ofSeconds(30));

        assertThat(pipeline.resolve(Platform.instagram))
                .isEqualTo(FAKE_DIRECTORY.resolve("ranking").resolve("instagram").resolve(PIPELINE));
        assertThat(pipeline.resolve(Platform.youtube))
                .isEqualTo(FAKE_DIRECTORY.resolve("ranking").resolve("youtube").resolve("youtube_ranking_links_snapshots.py"));
        assertThatThrownBy(() -> pipeline.findImageUrls(Platform.threads, List.of("https://www.threads.com/@a/post/b")))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    @DisplayName("파이프라인 파일은 저장소에 없어서, 폴더나 파일이 없어도 시작은 하고(경고 로그) 실행할 때 예외")
    void 파일이_없으면_실행할_때_예외() {
        for (Path directory : List.of(tempDir.resolve("none"), tempDir)) {
            PythonLinkThumbnailPipeline pipeline = new PythonLinkThumbnailPipeline(directory.toString(), "python3",
                    Duration.ofMinutes(1), keys());

            assertThatThrownBy(() -> pipeline.findImageUrls(Platform.instagram, List.of(POST)))
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("파일이 없습니다");
        }
    }

    private static PythonLinkThumbnailPipeline pipeline(Duration timeout) {
        return new PythonLinkThumbnailPipeline(FAKE_DIRECTORY.toString(), "python3", timeout, keys());
    }

    /** 두 플랫폼의 키 설정 */
    private static MockEnvironment keys() {
        return new MockEnvironment()
                .withProperty("RANKING_PLATFORM_KEY", KEY)
                .withProperty("PLATFORM_YOUTUBE_DATA_API_KEY", YOUTUBE_KEY);
    }

    private static void requirePython() {
        assumeTrue(PYTHON_AVAILABLE, "python3가 없어 건너뜀(CI는 .github/scripts/backend-test.sh에서 설치한다)");
    }

    private static Path fakeDirectory() {
        try {
            return Path.of(PythonLinkThumbnailPipelineTest.class.getResource("/pipelines/ranking/instagram/" + PIPELINE)
                    .toURI()).getParent().getParent().getParent();
        } catch (URISyntaxException e) {
            throw new IllegalStateException(e);
        }
    }

    private static boolean pythonAvailable() {
        try {
            Process process = new ProcessBuilder("python3", "--version").redirectErrorStream(true).start();
            process.getInputStream().transferTo(OutputStream.nullOutputStream());
            return process.waitFor(10, TimeUnit.SECONDS) && process.exitValue() == 0;
        } catch (IOException e) {
            return false;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            return false;
        }
    }
}
