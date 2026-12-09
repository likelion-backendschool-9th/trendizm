package com.trendizm.backend.ranking.adapter.out.process;

import com.trendizm.backend.ranking.application.port.out.external.LinkThumbnailPipeline;
import com.trendizm.backend.ranking.domain.enums.Platform;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.json.JsonMapper;

/**
 * 플랫폼의 썸네일 파이프라인(Platform.getSnapshotPipeline(), Python 파일)을 실행한다.
 * - 파일은 {trendizm.python.pipeline.dir}/ranking/{플랫폼 slug}/{파일 이름}이다. 예: ../python/ranking/youtube/youtube_ranking_links_snapshots.py
 *   폴더 기본값(../python)은 실행 위치(backend/) 기준이고, 저장소 루트의 python/을 가리킨다.
 *   python/ranking은 저장소에 넣지 않는다(.gitignore). 운영은 서버 /home/trendizm/python을 /data/python으로 연결하고
 *   환경 변수 TRENDIZM_PYTHON_PIPELINE_DIR로 그 경로를 준다(compose.prod.yaml). 같은 폴더의 cache/는 LocalRankingSnapshotFiles가 읽는다.
 * - 명령은 trendizm.ranking.pipeline.python(기본 python3)이다. Windows는 python이나 py로 바꾼다.
 * - 셸을 거치지 않고 "{명령} -I -X utf8 {파일}"로 실행한다. -I는 스크립트 폴더·현재 폴더의 다른 .py와 PYTHON* 환경 변수를
 *   쓰지 않게 하고, -X utf8은 입출력을 UTF-8로 고정한다.
 * - 게시물 주소는 표준 입력({"urls": [...]})으로 넘기고, 결과는 표준 출력({"imageUrls": {게시물 주소: 이미지 주소}})으로 받는다.
 *   명령줄 인자는 ps와 로그에 보여서 쓰지 않는다.
 * - 표준 오류는 줄마다 로그로 남긴다. 표준 출력과 동시에 읽는다(한쪽이라도 버퍼가 차면 Python이 멈춘다).
 * - 외부 API 키는 플랫폼마다 다르다(Platform.getSnapshotKey(). 예: youtube: PLATFORM_YOUTUBE_DATA_API_KEY).
 *   시작할 때 그 이름의 백엔드 설정을 읽어 두고, 실행할 때 같은 이름의 환경 변수로 넘긴다.
 *   로컬은 루트 .env(application-local.yml이 설정으로 읽는다), 운영은 compose.prod.yaml의 환경 변수다.
 *   키가 비어 있으면 Python을 실행하지 않고 IllegalStateException이다(이유가 상태 message에 그대로 보인다).
 *   Python에는 그 키 하나만 넘기고, 백엔드의 다른 환경 변수(DB 비밀번호, JWT 키, 다른 플랫폼의 키 등)는 물려주지 않는다.
 *   python/은 저장소 밖에서 고치는 파일이라 리뷰를 거치지 않기 때문이다. python 명령은 백엔드의 PATH로 찾으므로 PATH는 넘기지 않아도 된다.
 * - 시간 제한(trendizm.ranking.pipeline.timeout, 기본 30분)을 넘기거나 작업 스레드가 인터럽트되면(서버 종료) 먼저 SIGTERM(destroy)을
 *   보내 Python이 외부 API로 시작한 실행을 중단할 시간을 주고, TERMINATE_GRACE 안에 끝나지 않으면 강제 종료(destroyForcibly)한다.
 *   강제 종료(SIGKILL)는 Python이 받지 못해 외부 API로 시작한 실행이 계속 돈다.
 * - 시작할 때 Platform에 적힌 파일이 있는지 확인하고, 없으면 경고 로그만 남긴다. 저장소에 없는 파일이라 CI와 파일을 받지 않은
 *   팀원 환경에는 없기 때문이다. 없는 채로 실행하면 IllegalStateException이고, 서비스는 그 플랫폼의 링크를 실패로 남긴다.
 *   python 명령이 있는지는 실행할 때 드러난다.
 */
@Slf4j
@Component
public class PythonLinkThumbnailPipeline implements LinkThumbnailPipeline {

    /** SIGTERM을 보낸 뒤 Python이 외부 API로 시작한 실행을 중단하고 끝나기를 기다리는 시간. 지나면 강제 종료한다 */
    static final Duration TERMINATE_GRACE = Duration.ofSeconds(5);

    /** 표준 출력(결과 JSON)의 최대 크기. 게시물 수백 건이면 수백 KB다 */
    static final int MAX_OUTPUT_BYTES = 10 * 1024 * 1024;

    /** Python 폴더 아래 순위 파이프라인 폴더. 그 아래 플랫폼 slug 폴더에 파이프라인 파일이 있다 */
    static final String RANKING_FOLDER = "ranking";

    private static final JsonMapper JSON = JsonMapper.builder().build();

    private final Path directory;
    private final String python;
    private final Duration timeout;
    /** 파이프라인이 있는 플랫폼 → 그 파이프라인에 넘길 키(Platform.getSnapshotKey()의 설정 값). 설정이 없으면 빈 문자열 */
    private final Map<Platform, String> keys = new EnumMap<>(Platform.class);

    public PythonLinkThumbnailPipeline(@Value("${trendizm.python.pipeline.dir:../python}") String pythonDirectory,
                                       @Value("${trendizm.ranking.pipeline.python:python3}") String python,
                                       @Value("${trendizm.ranking.pipeline.timeout:30m}") Duration timeout,
                                       Environment environment) {
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("trendizm.ranking.pipeline.timeout은 0보다 커야 합니다: " + timeout);
        }
        this.directory = Path.of(pythonDirectory).toAbsolutePath().normalize().resolve(RANKING_FOLDER);
        this.python = python;
        this.timeout = timeout;
        for (Platform platform : Platform.values()) {
            if (platform.getSnapshotPipeline() == null) {
                continue;
            }
            String key = environment.getProperty(platform.getSnapshotKey(), "").strip();
            keys.put(platform, key);
            if (key.isEmpty()) {
                log.warn("{}가 설정되지 않았습니다. {} 썸네일 파이프라인을 실행하면 실패로 남습니다(로컬은 루트 .env에 적는다)",
                        platform.getSnapshotKey(), platform.getLabel());
            }
            if (!Files.isRegularFile(resolve(platform))) {
                log.warn("{} 썸네일 파이프라인 파일이 없습니다: {}. 저장소에 없는 파일이라 직접 둬야 합니다. "
                        + "없으면 {} 링크의 썸네일은 실패로 남습니다", platform.getLabel(), resolve(platform), platform.getLabel());
            }
        }
    }

    /** 표준 입력 */
    record PipelineInput(List<String> urls) {
    }

    /** 표준 출력 */
    record PipelineOutput(Map<String, String> imageUrls) {
    }

    @Override
    public Map<String, String> findImageUrls(Platform platform, List<String> postUrls) {
        Path file = resolve(platform);
        String pipeline = platform.getSnapshotPipeline();
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("썸네일 파이프라인 파일이 없습니다: " + file
                    + " (저장소에 없는 파일이라 직접 둬야 합니다. Python 폴더는 trendizm.python.pipeline.dir)");
        }
        if (postUrls.isEmpty()) {
            return Map.of();
        }
        String key = keys.getOrDefault(platform, "");
        if (key.isEmpty()) {
            throw new IllegalStateException(platform.getSnapshotKey() + "가 설정되지 않았습니다(로컬은 루트 .env, 운영은 서버 .env에 적는다)");
        }
        Process process = start(file, platform.getSnapshotKey(), key);
        Thread.ofVirtual().name("pipeline-stderr").start(() -> logLines(pipeline, process.getErrorStream()));
        FutureTask<byte[]> output = new FutureTask<>(() -> readOutput(process.getInputStream()));
        Thread.ofVirtual().name("pipeline-stdout").start(output);

        writeInput(pipeline, process, postUrls);
        awaitExit(pipeline, process);
        if (process.exitValue() != 0) {
            throw new IllegalStateException("썸네일 파이프라인이 실패했습니다(종료 코드 " + process.exitValue() + "): " + pipeline);
        }
        return parse(pipeline, outputOf(pipeline, output), postUrls);
    }

    /** {폴더}/{플랫폼 slug}/{파일 이름}. 파이프라인이 없는 플랫폼이면 IllegalArgumentException */
    Path resolve(Platform platform) {
        String pipeline = platform.getSnapshotPipeline();
        if (pipeline == null) {
            throw new IllegalArgumentException(platform.getLabel() + "에는 썸네일 파이프라인이 없습니다");
        }
        return directory.resolve(platform.name()).resolve(pipeline);
    }

    private Process start(Path file, String keyName, String key) {
        ProcessBuilder builder = new ProcessBuilder(python, "-I", "-X", "utf8", file.toString());
        builder.environment().clear();
        builder.environment().put(keyName, key);
        try {
            return builder.start();
        } catch (IOException e) {
            throw new UncheckedIOException("썸네일 파이프라인을 실행하지 못했습니다(" + python + "): " + file.getFileName(), e);
        }
    }

    private static void writeInput(String pipeline, Process process, List<String> postUrls) {
        try (OutputStream input = process.getOutputStream()) {
            input.write(JSON.writeValueAsBytes(new PipelineInput(postUrls)));
        } catch (IOException e) {
            // 입력을 다 읽기 전에 Python이 끝났다. 원인은 종료 코드와 표준 오류 로그로 남는다
            log.warn("썸네일 파이프라인에 입력을 넘기지 못함 {}: {}", pipeline, e.toString());
        }
    }

    /** 끝나기를 기다린다. 시간 제한을 넘기거나 인터럽트되면 멈추고 예외(인터럽트 표시는 남긴다) */
    private void awaitExit(String pipeline, Process process) {
        try {
            if (!process.waitFor(timeout.toNanos(), TimeUnit.NANOSECONDS)) {
                terminate(process);
                throw new IllegalStateException("썸네일 파이프라인이 " + timeout + " 안에 끝나지 않아 멈췄습니다: " + pipeline);
            }
        } catch (InterruptedException e) {
            terminate(process);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("작업이 멈춰 썸네일 파이프라인을 멈췄습니다: " + pipeline, e);
        }
    }

    /** SIGTERM(destroy)을 보내 Python이 외부 API로 시작한 실행을 중단할 시간을 주고, TERMINATE_GRACE 안에 끝나지 않으면 강제 종료한다 */
    private static void terminate(Process process) {
        process.destroy();
        try {
            if (process.waitFor(TERMINATE_GRACE.toNanos(), TimeUnit.NANOSECONDS)) {
                return;
            }
            log.warn("썸네일 파이프라인이 종료 신호 뒤 {} 안에 끝나지 않아 강제 종료합니다", TERMINATE_GRACE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        process.destroyForcibly();
    }

    /** 표준 출력을 끝까지 읽는다. MAX_OUTPUT_BYTES를 넘는 부분은 버린다(Python이 쓰다 멈추지 않게 끝까지 읽는다) */
    private static byte[] readOutput(InputStream stdout) throws IOException {
        try (stdout) {
            byte[] head = stdout.readNBytes(MAX_OUTPUT_BYTES + 1);
            stdout.transferTo(OutputStream.nullOutputStream());
            return head;
        }
    }

    private static byte[] outputOf(String pipeline, FutureTask<byte[]> output) {
        try {
            return output.get(TERMINATE_GRACE.toNanos(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("작업이 멈춰 썸네일 파이프라인 결과를 읽지 못했습니다: " + pipeline, e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("썸네일 파이프라인 결과를 읽지 못했습니다: " + pipeline, e);
        }
    }

    private static void logLines(String pipeline, InputStream stderr) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stderr, StandardCharsets.UTF_8))) {
            reader.lines().forEach(line -> log.info("[{}] {}", pipeline, line));
        } catch (IOException | UncheckedIOException e) {
            log.debug("썸네일 파이프라인 표준 오류를 끝까지 읽지 못함 {}: {}", pipeline, e.toString());
        }
    }

    /** 결과 JSON에서 요청한 주소의 이미지 주소만 꺼낸다. 형식이 아니면 IllegalStateException */
    private static Map<String, String> parse(String pipeline, byte[] output, List<String> postUrls) {
        if (output.length > MAX_OUTPUT_BYTES) {
            throw new IllegalStateException("썸네일 파이프라인 결과가 " + MAX_OUTPUT_BYTES + "바이트보다 큽니다: " + pipeline);
        }
        PipelineOutput parsed;
        try {
            parsed = JSON.readValue(output, PipelineOutput.class);
        } catch (JacksonException e) {
            throw new IllegalStateException("썸네일 파이프라인 결과가 JSON 형식이 아닙니다: " + pipeline, e);
        }
        if (parsed == null || parsed.imageUrls() == null) {
            throw new IllegalStateException("썸네일 파이프라인 결과에 imageUrls가 없습니다: " + pipeline);
        }
        Set<String> requested = Set.copyOf(postUrls);
        Map<String, String> imageUrls = new HashMap<>();
        parsed.imageUrls().forEach((postUrl, imageUrl) -> {
            if (requested.contains(postUrl) && imageUrl != null && !imageUrl.isBlank()) {
                imageUrls.put(postUrl, imageUrl);
            }
        });
        return Map.copyOf(imageUrls);
    }
}
