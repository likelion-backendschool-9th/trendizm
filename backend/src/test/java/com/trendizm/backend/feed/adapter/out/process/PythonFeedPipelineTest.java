package com.trendizm.backend.feed.adapter.out.process;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import com.trendizm.backend.feed.application.port.out.external.FeedPipeline.ProgressListener;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineCluster;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineLink;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineResult;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineRow;
import com.trendizm.backend.feed.domain.enums.FeedPlatform;
import java.io.IOException;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.mock.env.MockEnvironment;

/**
 * 가짜 파이프라인(src/test/resources/pipelines/feed/feed_pipeline.py)을 임시 Python 폴더의 feed/에 복사해 실제 python3로 실행한다.
 * 결과 폴더(cache/feeds_...)가 그 임시 폴더 아래에 생겨 build 폴더에 남지 않는다. 가짜 파이프라인은 외부에 접속하지 않는다.
 * python3가 없으면 Python을 실행하는 테스트는 건너뛴다. CI는 .github/scripts/backend-test.sh에서 python3를 설치한다.
 */
class PythonFeedPipelineTest {

    private static final String FOLDER = "feeds_20261206_153000";
    private static final boolean PYTHON_AVAILABLE = pythonAvailable();

    @TempDir
    Path pythonDirectory;

    @BeforeEach
    void copyFakePipeline() throws Exception {
        Path source = Path.of(PythonFeedPipelineTest.class.getResource("/pipelines/feed/feed_pipeline.py").toURI());
        Files.createDirectories(pythonDirectory.resolve("feed"));
        Files.copy(source, pythonDirectory.resolve("feed").resolve("feed_pipeline.py"));
    }

    @Test
    @DisplayName("대상과 기존 클러스터를 표준 입력으로 넘기고, 결과 폴더의 feed.csv를 줄마다 읽는다")
    void 결과() {
        requirePython();
        List<int[]> progress = new CopyOnWriteArrayList<>();

        FeedPipelineResult result = pipeline(Duration.ofSeconds(30)).collect(
                List.of(link(FeedPlatform.youtube, "f1-BaZrAS64", "쇼츠, 제목"),
                        link(FeedPlatform.instagram, "DgglpMLzLCk", "릴스 \"따옴표\"")),
                List.of("맛집", "방어 회"),
                (done, total) -> progress.add(new int[] {done, total}));

        assertThat(result.folder()).isEqualTo(FOLDER);
        assertThat(result.errorCount()).isEqualTo(1);
        assertThat(result.rows()).hasSize(5);
        FeedPipelineRow first = result.rows().getFirst();
        assertThat(first.line()).isEqualTo(2);
        assertThat(first.platform()).isEqualTo("youtube");
        assertThat(first.externalId()).isEqualTo("f1-BaZrAS64");
        assertThat(first.format()).isEqualTo("SHORT");
        assertThat(first.title()).isEqualTo("쇼츠, 제목");
        assertThat(first.thumbnailFile()).isEqualTo("youtube_f1-BaZrAS64.jpg");
        assertThat(first.sourceUrl()).isEqualTo("https://example.com/f1-BaZrAS64");
        assertThat(first.durationSeconds()).isEqualTo("34");
        assertThat(first.clusters()).containsExactly(new FeedPipelineCluster("맛집", 90),
                new FeedPipelineCluster("방어 회", 80), new FeedPipelineCluster("쉼표, 있는 이름", 70));
        assertThat(first.viewCount()).isEqualTo("100");
        assertThat(first.publishedAt()).isEqualTo("2026-12-01T10:00");
        assertThat(first.error()).isNull();
        assertThat(result.rows().get(1).title()).isEqualTo("릴스 \"따옴표\"");
        assertThat(progress).extracting(values -> values[0] + "/" + values[1]).containsExactly("1/2", "2/2");
    }

    @Test
    @DisplayName("표준 오류의 로그는 고치지 않고 나온 순서대로 넘기고, [실패] 줄은 이유도 따로 넘긴다. 진행 수를 알리는 줄은 로그로 넘기지 않는다")
    void 로그와_실패_이유() {
        requirePython();
        List<String> events = new CopyOnWriteArrayList<>();
        ProgressListener listener = new ProgressListener() {
            @Override
            public void onProgress(int done, int total) {
                events.add("진행 " + done + "/" + total);
            }

            @Override
            public void onReady(int ready, int total) {
                events.add("준비 " + ready + "/" + total);
            }

            @Override
            public void onError(String reason) {
                events.add("이유 " + reason);
            }

            @Override
            public void onLog(String line) {
                events.add("로그 " + line);
            }
        };

        pipeline(Duration.ofSeconds(30)).collect(List.of(link(FeedPlatform.youtube, "f1-BaZrAS64", "제목"),
                link(FeedPlatform.instagram, "DgglpMLzLCk", "실패")), List.of(), listener);

        assertThat(events).containsExactly(
                "준비 2/2",
                "진행 1/2",
                "로그 [실패] instagram DgglpMLzLCk (analysis): Gemini 분석 → HTTP 403 {\"error\": \"(거절): 이유\"}",
                "이유 Gemini 분석 → HTTP 403 {\"error\": \"(거절): 이유\"}",
                "진행 2/2",
                "로그 로그 한 줄");
    }

    @Test
    @DisplayName("알림을 받는 쪽이 예외를 던져도 표준 오류를 끝까지 읽고 결과를 준다")
    void 알림_실패() {
        requirePython();

        FeedPipelineResult result = pipeline(Duration.ofSeconds(30)).collect(
                List.of(link(FeedPlatform.youtube, "f1-BaZrAS64", "제목")), List.of(), (done, total) -> {
                    throw new IllegalStateException("일부러 실패");
                });

        assertThat(result.folder()).isEqualTo(FOLDER);
    }

    @Test
    @DisplayName("열 개수가 헤더와 다른 줄은 error에 이유를 담고, clusters가 이름·연관도 객체의 JSON 배열이 아닌 줄은 clusters가 null")
    void 틀린_줄() {
        requirePython();

        List<FeedPipelineRow> rows = pipeline(Duration.ofSeconds(30))
                .collect(List.of(link(FeedPlatform.youtube, "f1-BaZrAS64", "제목")), List.of(), (done, total) -> {
                }).rows();

        assertThat(rows.get(1).error()).contains("열이 2개");
        assertThat(rows.get(2).error()).isNull();
        assertThat(rows.get(2).clusters()).isNull();
        // 예전 형식(이름만 있는 배열)
        assertThat(rows.get(3).error()).isNull();
        assertThat(rows.get(3).clusters()).isNull();
    }

    @Test
    @DisplayName("키는 비어 있지 않은 것만 같은 이름의 환경 변수로 넘기고, 백엔드의 다른 환경 변수는 넘기지 않는다")
    void 키를_넘긴다() {
        requirePython();
        PythonFeedPipeline pipeline = new PythonFeedPipeline(pythonDirectory.toString(), "python3",
                Duration.ofSeconds(30), "test-gemini-key",
                new MockEnvironment().withProperty("RANKING_PLATFORM_KEY", "test-platform")
                        .withProperty("PLATFORM_YOUTUBE_DATA_API_KEY", " ")
                        .withProperty("PLATFORM_X_BEARER_TOKEN", "test-x"));

        FeedPipelineResult result = pipeline.collect(List.of(link(FeedPlatform.x, "123", "제목")), List.of(),
                (done, total) -> {
                });

        // 가짜 파이프라인은 받은 환경 변수 이름을 profile_name에 적는다. Python이 스스로 넣는 변수(LC_CTYPE 등)는 뺀다
        assertThat(List.of(result.rows().getFirst().profileName().split(" ")))
                .filteredOn(name -> !name.startsWith("LC_") && !name.equals("__CF_USER_TEXT_ENCODING"))
                .containsExactlyInAnyOrder("GEMINI_API_KEY", "RANKING_PLATFORM_KEY", "PLATFORM_X_BEARER_TOKEN");
    }

    @Test
    @DisplayName("Gemini 키가 없으면 실행하지 않고 예외")
    void Gemini_키가_없으면_실행하지_않음() {
        PythonFeedPipeline pipeline = new PythonFeedPipeline(pythonDirectory.toString(), "python3",
                Duration.ofSeconds(30), " ", new MockEnvironment());

        assertThatThrownBy(() -> pipeline.collect(List.of(link(FeedPlatform.youtube, "exit", "")), List.of(),
                (done, total) -> {
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("Gemini 키");
    }

    @Test
    @DisplayName("파이프라인 파일이 없으면 실행할 때 예외(시작은 경고 로그만)")
    void 파일이_없으면_예외() {
        PythonFeedPipeline pipeline = new PythonFeedPipeline(pythonDirectory.resolve("none").toString(), "python3",
                Duration.ofSeconds(30), "test-gemini-key", new MockEnvironment());

        assertThatThrownBy(() -> pipeline.collect(List.of(link(FeedPlatform.youtube, "a", "")), List.of(),
                (done, total) -> {
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("파일이 없습니다");
    }

    @Test
    @DisplayName("종료 코드가 0이 아니면 예외")
    void 종료_코드() {
        requirePython();

        assertThatThrownBy(() -> pipeline(Duration.ofSeconds(30)).collect(
                List.of(link(FeedPlatform.youtube, "exit", "")), List.of(), (done, total) -> {
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("종료 코드 3");
    }

    @Test
    @DisplayName("결과 폴더 이름이 형식(feeds_YYYYMMDD_HHmmSS)과 다르면 읽지 않고 예외")
    void 결과_폴더_형식() {
        requirePython();

        assertThatThrownBy(() -> pipeline(Duration.ofSeconds(30)).collect(
                List.of(link(FeedPlatform.youtube, "badfolder", "")), List.of(), (done, total) -> {
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("결과 폴더");
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Windows의 destroy()는 신호 없이 바로 끝낸다")
    @DisplayName("시간 제한을 넘기면 SIGTERM을 먼저 보내 Python이 정리(Instagram·TikTok 호출 코드의 실행 중단)할 수 있게 하고 예외")
    void 시간_초과() {
        requirePython();
        Path marker = pythonDirectory.resolve("terminated");

        assertThatThrownBy(() -> pipeline(Duration.ofSeconds(2)).collect(
                List.of(new FeedPipelineLink(FeedPlatform.youtube, "sleep", marker.toString(), null, null, null)),
                List.of(), (done, total) -> {
                }))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("끝나지 않아");
        assertThat(marker).exists();
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Windows의 destroy()는 신호 없이 바로 끝낸다")
    @DisplayName("작업 스레드가 인터럽트되면(서버 종료) SIGTERM으로 멈추고, 인터럽트 표시를 남긴 채 예외")
    void 인터럽트() throws InterruptedException {
        requirePython();
        Path marker = pythonDirectory.resolve("terminated");
        PythonFeedPipeline pipeline = pipeline(Duration.ofMinutes(1));
        AtomicReference<Throwable> thrown = new AtomicReference<>();
        AtomicBoolean interrupted = new AtomicBoolean();

        Thread worker = Thread.ofPlatform().start(() -> {
            try {
                pipeline.collect(List.of(new FeedPipelineLink(FeedPlatform.youtube, "sleep", marker.toString(), null,
                        null, null)), List.of(), (done, total) -> {
                });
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
    @DisplayName("썸네일은 결과 폴더의 thumbnails 안 파일만 읽는다. 폴더·파일 이름이 형식과 다르거나 없는 파일이면 empty")
    void 썸네일_읽기() throws IOException {
        Path thumbnails = pythonDirectory.resolve("cache").resolve(FOLDER).resolve("thumbnails");
        Files.createDirectories(thumbnails);
        Files.write(thumbnails.resolve("instagram_A1.jpg"), new byte[] {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF});
        Files.writeString(pythonDirectory.resolve("cache").resolve(FOLDER).resolve("feed.csv"), "secret");
        PythonFeedPipeline pipeline = pipeline(Duration.ofSeconds(30));

        assertThat(pipeline.readThumbnail(FOLDER, "instagram_A1.jpg")).hasValueSatisfying(
                content -> assertThat(content).hasSize(3));
        assertThat(pipeline.readThumbnail(FOLDER, "instagram_none.jpg")).isEmpty();
        assertThat(pipeline.readThumbnail(FOLDER, "../feed.csv")).isEmpty();
        assertThat(pipeline.readThumbnail(FOLDER, "instagram_A1.txt")).isEmpty();
        assertThat(pipeline.readThumbnail("../" + FOLDER, "instagram_A1.jpg")).isEmpty();
        assertThat(pipeline.readThumbnail("feeds_x", "instagram_A1.jpg")).isEmpty();
    }

    private PythonFeedPipeline pipeline(Duration timeout) {
        return new PythonFeedPipeline(pythonDirectory.toString(), "python3", timeout, "test-gemini-key",
                new MockEnvironment());
    }

    private static FeedPipelineLink link(FeedPlatform platform, String externalId, String title) {
        return new FeedPipelineLink(platform, externalId, "https://example.com/" + externalId, title, "설명",
                LocalDateTime.of(2026, 12, 1, 10, 0));
    }

    private static void requirePython() {
        assumeTrue(PYTHON_AVAILABLE, "python3가 없어 건너뜀(CI는 .github/scripts/backend-test.sh에서 설치한다)");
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
