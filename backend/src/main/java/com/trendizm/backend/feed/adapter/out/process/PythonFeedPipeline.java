package com.trendizm.backend.feed.adapter.out.process;

import com.trendizm.backend.feed.application.port.out.external.FeedPipeline;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineCluster;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineLink;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineResult;
import com.trendizm.backend.feed.application.port.out.external.FeedPipelineRow;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.io.UncheckedIOException;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.MappingIterator;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.dataformat.csv.CsvMapper;
import tools.jackson.dataformat.csv.CsvReadFeature;

/**
 * 피드 수집 파이프라인(python/feed/feed_pipeline.py)을 실행하고 결과 폴더의 feed.csv를 읽는다.
 * 실행 방식은 순위 썸네일 파이프라인(ranking PythonLinkThumbnailPipeline)과 같다.
 * - 파일은 {trendizm.python.pipeline.dir}/feed/feed_pipeline.py이고, 결과 폴더는 같은 Python 폴더의 cache/feeds_YYYYMMDD_HHmmSS다.
 *   폴더 기본값(../python)은 실행 위치(backend/) 기준이고 저장소 루트의 python/을 가리킨다. 운영은 서버 /home/trendizm/python을
 *   /data/python으로 연결하고(읽기 전용), 결과를 쓰는 cache만 쓰기 가능으로 따로 연결한다(compose.prod.yaml).
 * - 명령은 trendizm.feed.pipeline.python(기본 python3)이다. Windows는 python이나 py로 바꾼다.
 * - 셸을 거치지 않고 "{명령} -I -X utf8 {파일}"로 실행한다. -I는 스크립트 폴더·현재 폴더의 다른 .py와 PYTHON* 환경 변수를
 *   쓰지 않게 하고, -X utf8은 입출력을 UTF-8로 고정한다.
 * - 대상은 표준 입력({"links": [...], "clusters": [...]})으로 넘기고, 결과는 표준 출력({"folder", "rows", "errors"})으로 받는다.
 *   명령줄 인자는 ps와 로그에 보여서 쓰지 않는다.
 * - 표준 오류는 줄마다 로그로 남기고 진행 알림(ProgressListener)으로도 넘긴다. "progress {처리}/{전체}"와
 *   "ready {정보를 받은 수}/{전체}" 줄은 로그가 아니라 진행 수다. "[실패] {플랫폼} {ID} ({단계}): {이유}" 줄은 이유도 따로 넘긴다.
 *   표준 출력과 동시에 읽는다(한쪽이라도 버퍼가 차면 Python이 멈춘다).
 * - 외부 API 키 네 개(PIPELINE_KEYS)를 시작할 때 백엔드 설정에서 읽어 두고, 실행할 때 같은 이름의 환경 변수로 넘긴다.
 *   로컬은 루트 .env(application-local.yml이 설정으로 읽는다), 운영은 compose.prod.yaml의 환경 변수다.
 *   Gemini 키는 다른 Gemini 호출과 같은 설정(trendizm.gemini.api-key, 없으면 GEMINI_API_KEY)을 읽는다. 없으면 실행하지 않고 실패다.
 *   다른 키가 비어 있으면 넘기지 않고, 파이프라인이 그 플랫폼의 영상을 처리하지 못한 것으로 남긴다.
 *   Python에는 이 키들만 넘기고, 백엔드의 다른 환경 변수(DB 비밀번호, JWT 키 등)는 물려주지 않는다.
 *   python/은 저장소 밖에서 고칠 수 있는 폴더라 리뷰를 거치지 않을 수 있기 때문이다. python 명령은 백엔드의 PATH로 찾는다.
 * - 시간 제한(trendizm.feed.pipeline.timeout, 기본 6시간)을 넘기거나 작업 스레드가 인터럽트되면(서버 종료) 먼저 SIGTERM(destroy)을
 *   보내 Python이 Instagram·TikTok 호출 코드가 시작한 실행을 중단할 시간을 주고, TERMINATE_GRACE 안에 끝나지 않으면 강제 종료(destroyForcibly)한다.
 * - 시작할 때 파일이 있는지 확인하고, 없으면 경고 로그만 남긴다. 실행하면 IllegalStateException이다.
 */
@Slf4j
@Component
public class PythonFeedPipeline implements FeedPipeline {

    /** SIGTERM을 보낸 뒤 Python이 Instagram·TikTok 호출 코드의 실행을 중단하고 끝나기를 기다리는 시간. 지나면 강제 종료한다 */
    static final Duration TERMINATE_GRACE = Duration.ofSeconds(5);

    /** 표준 출력(결과 요약 JSON)의 최대 크기 */
    static final int MAX_OUTPUT_BYTES = 64 * 1024;

    /** feed.csv 최대 크기. 영상 한 건이 1KB 안팎이다 */
    static final long MAX_CSV_BYTES = 50L * 1024 * 1024;

    /** 썸네일 파일 최대 크기. 순위 썸네일 받기의 한도(HttpThumbnailImageDownloader.MAX_IMAGE_BYTES)와 같다 */
    static final long MAX_THUMBNAIL_BYTES = 5L * 1024 * 1024;

    /** Python 폴더 아래 파이프라인 파일 */
    static final String PIPELINE_FOLDER = "feed";
    static final String PIPELINE_FILE = "feed_pipeline.py";

    /** Python 폴더 아래 결과 폴더들의 상위 폴더 */
    static final String CACHE_FOLDER = "cache";

    /** Gemini 키를 넘기는 환경 변수 이름 */
    static final String GEMINI_KEY = "GEMINI_API_KEY";

    /** Gemini 말고 넘기는 키. 설정 이름과 환경 변수 이름이 같다 */
    static final List<String> PLATFORM_KEYS = List.of(
            "RANKING_PLATFORM_KEY",          // Instagram·TikTok 호출 코드
            "PLATFORM_YOUTUBE_DATA_API_KEY", // YouTube Data API
            "PLATFORM_X_BEARER_TOKEN");      // X API

    /** feed.csv의 열. 순서는 상관없다 */
    static final List<String> COLUMNS = List.of("platform", "external_id", "format", "title", "profile_name",
            "thumbnail_file", "source_url", "duration_seconds", "clusters", "view_count", "published_at");

    private static final Pattern FOLDER = Pattern.compile("^feeds_\\d{8}_\\d{6}$");
    private static final Pattern THUMBNAIL_FILE =
            Pattern.compile("^[a-z]{1,20}_[A-Za-z0-9_-]{1,64}\\.(?:jpg|png|webp|gif)$");
    private static final Pattern PROGRESS = Pattern.compile("^(progress|ready) (\\d{1,9})/(\\d{1,9})$");
    private static final Pattern ERROR = Pattern.compile("^\\[실패] \\S+ \\S+ \\([^)]*\\): (.*)$");

    private static final JsonMapper JSON = JsonMapper.builder().build();
    // 빈 줄도 한 행으로 읽어야 행의 시작 줄 번호가 맞는다. 빈 줄은 아래에서 직접 건너뛴다
    private static final CsvMapper CSV = CsvMapper.builder().enable(CsvReadFeature.WRAP_AS_ARRAY).build();

    private final Path file;
    private final Path cache;
    private final String python;
    private final Duration timeout;
    /** 환경 변수 이름 → 값. 비어 있는 키는 넣지 않는다 */
    private final Map<String, String> keys = new LinkedHashMap<>();

    public PythonFeedPipeline(@Value("${trendizm.python.pipeline.dir:../python}") String pythonDirectory,
                              @Value("${trendizm.feed.pipeline.python:python3}") String python,
                              @Value("${trendizm.feed.pipeline.timeout:6h}") Duration timeout,
                              @Value("${trendizm.gemini.api-key:${GEMINI_API_KEY:}}") String geminiKey,
                              Environment environment) {
        if (timeout.isNegative() || timeout.isZero()) {
            throw new IllegalArgumentException("trendizm.feed.pipeline.timeout은 0보다 커야 합니다: " + timeout);
        }
        Path directory = Path.of(pythonDirectory).toAbsolutePath().normalize();
        this.file = directory.resolve(PIPELINE_FOLDER).resolve(PIPELINE_FILE);
        this.cache = directory.resolve(CACHE_FOLDER);
        this.python = python;
        this.timeout = timeout;
        if (!geminiKey.isBlank()) {
            keys.put(GEMINI_KEY, geminiKey.strip());
        }
        for (String name : PLATFORM_KEYS) {
            String key = environment.getProperty(name, "").strip();
            if (key.isEmpty()) {
                log.warn("{}가 설정되지 않았습니다. 피드 수집에서 그 키를 쓰는 플랫폼의 영상은 처리하지 못합니다(로컬은 루트 .env에 적는다)",
                        name);
            } else {
                keys.put(name, key);
            }
        }
        if (!Files.isRegularFile(file)) {
            log.warn("피드 수집 파이프라인 파일이 없습니다: {}. 저장소의 python/feed/feed_pipeline.py를 그 위치에 둬야 합니다", file);
        }
    }

    /** 표준 입력 */
    record PipelineInput(List<InputLink> links, List<String> clusters) {
    }

    /** 표준 입력의 영상 하나. publishedAt은 한국 시각 ISO 형식, 모르면 null */
    record InputLink(String platform, String externalId, String url, String title, String description,
                     String publishedAt) {

        static InputLink from(FeedPipelineLink link) {
            return new InputLink(link.platform().name(), link.externalId(), link.url(), link.title(),
                    link.description(), link.publishedAt() == null ? null : link.publishedAt().toString());
        }
    }

    /** 표준 출력 */
    record PipelineOutput(String folder, Integer rows, Integer errors) {
    }

    @Override
    public FeedPipelineResult collect(List<FeedPipelineLink> links, List<String> clusterNames,
                                      ProgressListener listener) {
        if (!Files.isRegularFile(file)) {
            throw new IllegalStateException("피드 수집 파이프라인 파일이 없습니다: " + file
                    + " (저장소의 python/feed/feed_pipeline.py. Python 폴더는 trendizm.python.pipeline.dir)");
        }
        if (!keys.containsKey(GEMINI_KEY)) {
            throw new IllegalStateException("Gemini 키가 설정되지 않았습니다(로컬은 루트 .env의 GEMINI_API_KEY, 운영은 서버 .env)");
        }
        Process process = start();
        Thread stderr = Thread.ofVirtual().name("feed-pipeline-stderr")
                .start(() -> readErrors(process.getErrorStream(), listener));
        FutureTask<byte[]> output = new FutureTask<>(() -> readOutput(process.getInputStream()));
        Thread.ofVirtual().name("feed-pipeline-stdout").start(output);

        writeInput(process, new PipelineInput(links.stream().map(InputLink::from).toList(), clusterNames));
        awaitExit(process);
        joinQuietly(stderr);
        if (process.exitValue() != 0) {
            throw new IllegalStateException("피드 수집 파이프라인이 실패했습니다(종료 코드 " + process.exitValue()
                    + "). 이유는 서버 로그의 [feed_pipeline] 줄에 있습니다");
        }
        PipelineOutput parsed = parseOutput(outputOf(output));
        List<FeedPipelineRow> rows = readCsv(cache.resolve(parsed.folder()).resolve("feed.csv"));
        if (parsed.rows() != null && parsed.rows() != rows.size()) {
            log.warn("피드 수집 파이프라인이 알린 줄 수({})와 feed.csv의 줄 수({})가 다릅니다", parsed.rows(), rows.size());
        }
        return new FeedPipelineResult(parsed.folder(), rows, parsed.errors() == null ? 0 : parsed.errors());
    }

    @Override
    public Optional<byte[]> readThumbnail(String folder, String filename) {
        if (folder == null || !FOLDER.matcher(folder).matches()
                || filename == null || !THUMBNAIL_FILE.matcher(filename).matches()) {
            return Optional.empty();
        }
        Path thumbnails = cache.resolve(folder).resolve("thumbnails");
        Path thumbnail = thumbnails.resolve(filename).normalize();
        if (!thumbnails.equals(thumbnail.getParent()) || !Files.isRegularFile(thumbnail)) {
            return Optional.empty();
        }
        try {
            if (Files.size(thumbnail) > MAX_THUMBNAIL_BYTES) {
                return Optional.empty();
            }
            return Optional.of(Files.readAllBytes(thumbnail));
        } catch (IOException e) {
            log.warn("피드 썸네일 파일을 읽지 못함 {}: {}", thumbnail, e.toString());
            return Optional.empty();
        }
    }

    private Process start() {
        ProcessBuilder builder = new ProcessBuilder(python, "-I", "-X", "utf8", file.toString());
        builder.environment().clear();
        builder.environment().putAll(keys);
        try {
            return builder.start();
        } catch (IOException e) {
            throw new UncheckedIOException("피드 수집 파이프라인을 실행하지 못했습니다(" + python + "): " + file, e);
        }
    }

    private static void writeInput(Process process, PipelineInput input) {
        try (OutputStream stdin = process.getOutputStream()) {
            stdin.write(JSON.writeValueAsBytes(input));
        } catch (IOException e) {
            // 입력을 다 읽기 전에 Python이 끝났다. 원인은 종료 코드와 표준 오류 로그로 남는다
            log.warn("피드 수집 파이프라인에 입력을 넘기지 못함: {}", e.toString());
        }
    }

    /** 끝나기를 기다린다. 시간 제한을 넘기거나 인터럽트되면 멈추고 예외(인터럽트 표시는 남긴다) */
    private void awaitExit(Process process) {
        try {
            if (!process.waitFor(timeout.toNanos(), TimeUnit.NANOSECONDS)) {
                terminate(process);
                throw new IllegalStateException("피드 수집 파이프라인이 " + timeout + " 안에 끝나지 않아 멈췄습니다");
            }
        } catch (InterruptedException e) {
            terminate(process);
            Thread.currentThread().interrupt();
            throw new IllegalStateException("작업이 멈춰 피드 수집 파이프라인을 멈췄습니다", e);
        }
    }

    /** SIGTERM(destroy)을 보내 Python이 Instagram·TikTok 호출 코드의 실행을 중단할 시간을 주고, TERMINATE_GRACE 안에 끝나지 않으면 강제 종료한다 */
    private static void terminate(Process process) {
        process.destroy();
        try {
            if (process.waitFor(TERMINATE_GRACE.toNanos(), TimeUnit.NANOSECONDS)) {
                return;
            }
            log.warn("피드 수집 파이프라인이 종료 신호 뒤 {} 안에 끝나지 않아 강제 종료합니다", TERMINATE_GRACE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
        process.destroyForcibly();
    }

    /** 표준 오류를 끝까지 읽기를 TERMINATE_GRACE만큼 기다린다. 마지막 진행 알림과 로그가 결과보다 늦게 오지 않게 한다 */
    private static void joinQuietly(Thread thread) {
        try {
            thread.join(TERMINATE_GRACE);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    /** 표준 출력을 끝까지 읽는다. MAX_OUTPUT_BYTES를 넘는 부분은 버린다(Python이 쓰다 멈추지 않게 끝까지 읽는다) */
    private static byte[] readOutput(InputStream stdout) throws IOException {
        try (stdout) {
            byte[] head = stdout.readNBytes(MAX_OUTPUT_BYTES + 1);
            stdout.transferTo(OutputStream.nullOutputStream());
            return head;
        }
    }

    private static byte[] outputOf(FutureTask<byte[]> output) {
        try {
            return output.get(TERMINATE_GRACE.toNanos(), TimeUnit.NANOSECONDS);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException("작업이 멈춰 피드 수집 파이프라인 결과를 읽지 못했습니다", e);
        } catch (ExecutionException | TimeoutException e) {
            throw new IllegalStateException("피드 수집 파이프라인 결과를 읽지 못했습니다", e);
        }
    }

    /** 표준 오류를 줄마다 로그로 남기고 listener로 넘긴다. listener가 실패해도 끝까지 읽는다 */
    private static void readErrors(InputStream stderr, ProgressListener listener) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(stderr, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                Matcher progress = PROGRESS.matcher(line);
                boolean isProgress = progress.matches();
                if (!isProgress) {
                    log.info("[feed_pipeline] {}", line);
                }
                try {
                    if (isProgress) {
                        notifyProgress(progress, listener);
                    } else {
                        notifyLog(line, listener);
                    }
                } catch (RuntimeException e) {
                    log.warn("피드 수집 진행 알림 처리 실패: {}", e.toString());
                }
            }
        } catch (IOException | UncheckedIOException e) {
            log.debug("피드 수집 파이프라인 표준 오류를 끝까지 읽지 못함: {}", e.toString());
        }
    }

    private static void notifyProgress(Matcher progress, ProgressListener listener) {
        int count = Integer.parseInt(progress.group(2));
        int total = Integer.parseInt(progress.group(3));
        if (progress.group(1).equals("ready")) {
            listener.onReady(count, total);
        } else {
            listener.onProgress(count, total);
        }
    }

    private static void notifyLog(String line, ProgressListener listener) {
        listener.onLog(line);
        Matcher error = ERROR.matcher(line);
        if (error.matches()) {
            listener.onError(error.group(1));
        }
    }

    /** 결과 요약 JSON. 형식이 아니거나 결과 폴더 이름이 형식(feeds_YYYYMMDD_HHmmSS)과 다르면 IllegalStateException */
    private static PipelineOutput parseOutput(byte[] output) {
        if (output.length > MAX_OUTPUT_BYTES) {
            throw new IllegalStateException("피드 수집 파이프라인 결과가 " + MAX_OUTPUT_BYTES + "바이트보다 큽니다");
        }
        PipelineOutput parsed;
        try {
            parsed = JSON.readValue(output, PipelineOutput.class);
        } catch (JacksonException e) {
            throw new IllegalStateException("피드 수집 파이프라인 결과가 JSON 형식이 아닙니다", e);
        }
        if (parsed == null || parsed.folder() == null || !FOLDER.matcher(parsed.folder()).matches()) {
            throw new IllegalStateException("피드 수집 파이프라인 결과에 결과 폴더(feeds_YYYYMMDD_HHmmSS)가 없습니다");
        }
        return parsed;
    }

    /** feed.csv를 읽는다. 파일이 없거나, 크거나, UTF-8이 아니거나, 헤더에 열이 빠졌거나, CSV 문법이 틀리면 IllegalStateException */
    static List<FeedPipelineRow> readCsv(Path csv) {
        String text = decode(csv);
        List<FeedPipelineRow> rows = new ArrayList<>();
        Map<String, Integer> columns = null;
        int width = 0;
        try (MappingIterator<String[]> iterator = CSV.readerFor(String[].class).readValues(text)) {
            while (true) {
                int line = iterator.currentLocation().getLineNr(); // 다음 행이 시작하는 줄
                if (!iterator.hasNextValue()) {
                    break;
                }
                String[] cells = iterator.nextValue();
                if (Arrays.stream(cells).allMatch(String::isBlank)) {
                    continue;
                }
                if (columns == null) {
                    columns = header(cells, csv);
                    width = cells.length;
                    continue;
                }
                if (cells.length != width) {
                    rows.add(new FeedPipelineRow(line, "", "", "", "", "", "", "", "", null, "", "",
                            "열이 " + cells.length + "개입니다. 헤더는 " + width + "개입니다."));
                    continue;
                }
                Map<String, Integer> index = columns;
                rows.add(new FeedPipelineRow(line,
                        cells[index.get("platform")],
                        cells[index.get("external_id")],
                        cells[index.get("format")],
                        cells[index.get("title")],
                        cells[index.get("profile_name")],
                        cells[index.get("thumbnail_file")],
                        cells[index.get("source_url")],
                        cells[index.get("duration_seconds")],
                        clusterList(cells[index.get("clusters")]),
                        cells[index.get("view_count")],
                        cells[index.get("published_at")],
                        null));
            }
        } catch (JacksonException e) {
            throw new IllegalStateException("feed.csv의 CSV 형식이 올바르지 않습니다: " + csv, e);
        }
        if (columns == null) {
            throw new IllegalStateException("feed.csv에 헤더 줄이 없습니다: " + csv);
        }
        return rows;
    }

    private static String decode(Path csv) {
        try {
            if (!Files.isRegularFile(csv)) {
                throw new IllegalStateException("feed.csv가 없습니다: " + csv);
            }
            if (Files.size(csv) > MAX_CSV_BYTES) {
                throw new IllegalStateException("feed.csv가 " + MAX_CSV_BYTES + "바이트보다 큽니다: " + csv);
            }
            String text = StandardCharsets.UTF_8.newDecoder()
                    .onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT)
                    .decode(ByteBuffer.wrap(Files.readAllBytes(csv)))
                    .toString();
            return text.startsWith("\uFEFF") ? text.substring(1) : text;
        } catch (CharacterCodingException e) {
            throw new IllegalStateException("feed.csv가 UTF-8이 아닙니다: " + csv, e);
        } catch (IOException e) {
            throw new UncheckedIOException("feed.csv를 읽지 못했습니다: " + csv, e);
        }
    }

    private static Map<String, Integer> header(String[] cells, Path csv) {
        Map<String, Integer> columns = new HashMap<>();
        for (int i = 0; i < cells.length; i++) {
            columns.putIfAbsent(cells[i].strip(), i);
        }
        List<String> missing = COLUMNS.stream().filter(column -> !columns.containsKey(column)).toList();
        if (!missing.isEmpty()) {
            throw new IllegalStateException("feed.csv 헤더에 열이 없습니다: " + missing + " (" + csv + ")");
        }
        return columns;
    }

    /**
     * {"name": 문자열, "relevance": 정수} 객체의 JSON 배열. 아니면(문법 오류, 배열이 아님, 이름이 문자열이 아니거나 연관도가 int 범위의
     * 정수가 아닌 값) null. 예전 형식(이름만 있는 문자열 배열)도 null이다. 문자열 "50"을 수로 바꾸는 식의 변환은 하지 않는다
     */
    private static List<FeedPipelineCluster> clusterList(String cell) {
        try {
            JsonNode root = JSON.readTree(cell);
            if (root == null || !root.isArray()) {
                return null;
            }
            List<FeedPipelineCluster> clusters = new ArrayList<>();
            for (JsonNode node : root) {
                JsonNode name = node.get("name");
                JsonNode relevance = node.get("relevance");
                if (!node.isObject() || name == null || !name.isString() || relevance == null
                        || !relevance.isIntegralNumber() || !relevance.canConvertToInt()) {
                    return null;
                }
                clusters.add(new FeedPipelineCluster(name.stringValue(), relevance.intValue()));
            }
            return clusters;
        } catch (JacksonException e) {
            return null;
        }
    }
}
