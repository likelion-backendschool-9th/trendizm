package com.trendizm.backend.ranking.adapter.out.storage;

import com.trendizm.backend.ranking.application.port.out.external.RankingSnapshotFile;
import com.trendizm.backend.ranking.application.port.out.external.RankingSnapshotFiles;
import com.trendizm.backend.ranking.domain.enums.Platform;
import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.Comparator;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * 수집 파이프라인이 남긴 순위 CSV를 Python 폴더(trendizm.python.pipeline.dir, 기본 ../python)의 cache/에서 찾는다.
 * 기본값은 실행 위치(backend/) 기준이라 저장소 루트의 python/cache를 가리킨다. python/cache는 저장소에 넣지 않는다(.gitignore).
 * 운영은 서버 /home/trendizm/python을 /data/python으로 연결한다(compose.prod.yaml, PythonLinkThumbnailPipeline과 같은 폴더).
 * - 이름이 정확히 ranking_{platform}_{YYYYMMDD}_{HHmmss}인 폴더만 본다. 뒤에 다른 말이 붙은 폴더(…_summary, …_langtest 등)와
 *   다른 이름의 폴더(instagram_keyword_results_… 등)는 보지 않는다. 날짜·시각이 실제로 없는 값(예: 20261399)이어도 보지 않는다.
 * - 그중 ranking_{platform}.csv가 있는 폴더에서 이름의 날짜·시각이 가장 늦은 것을 고른다. 파일 수정 시각은 복사하면 바뀌어서 쓰지 않는다.
 * - 폴더와 파일은 심볼릭 링크를 따라가지 않는다. 설정한 폴더 밖의 파일을 읽지 않게 하기 위해서다.
 * - 폴더가 없으면(CI, 수집을 돌리지 않은 환경) 찾지 못한 것으로 본다. 저장소에 없는 폴더라 시작할 때 검사하지 않는다.
 */
@Component
public class LocalRankingSnapshotFiles implements RankingSnapshotFiles {

    private static final DateTimeFormatter RUN_AT =
            DateTimeFormatter.ofPattern("uuuuMMdd_HHmmss").withResolverStyle(ResolverStyle.STRICT);

    /** Python 폴더 아래 수집 결과 폴더 */
    static final String CACHE_FOLDER = "cache";

    private final Path directory;

    public LocalRankingSnapshotFiles(@Value("${trendizm.python.pipeline.dir:../python}") String pythonDirectory) {
        this.directory = Path.of(pythonDirectory).toAbsolutePath().normalize().resolve(CACHE_FOLDER);
    }

    @Override
    public Optional<RankingSnapshotFile> findLatest(Platform platform, int maxBytes) {
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) {
            return Optional.empty();
        }
        Pattern folderName = Pattern.compile(Pattern.quote("ranking_" + platform.name() + "_") + "(\\d{8}_\\d{6})");
        String filename = "ranking_" + platform.name() + ".csv";
        Map<Path, LocalDateTime> candidates;
        try (Stream<Path> children = Files.list(directory)) {
            candidates = children
                    .filter(folder -> Files.isDirectory(folder, LinkOption.NOFOLLOW_LINKS))
                    .filter(folder -> Files.isRegularFile(folder.resolve(filename), LinkOption.NOFOLLOW_LINKS))
                    .flatMap(folder -> runAt(folderName, folder).map(at -> Map.entry(folder, at)).stream())
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
        } catch (IOException e) {
            throw new UncheckedIOException("수집 결과 폴더를 읽지 못했습니다: " + directory, e);
        }
        return candidates.entrySet().stream()
                .max(Map.Entry.comparingByValue(Comparator.naturalOrder()))
                .map(latest -> read(latest.getKey(), filename, maxBytes));
    }

    /** 폴더 이름이 ranking_{platform}_{YYYYMMDD}_{HHmmss}이면 그 날짜·시각 */
    private static Optional<LocalDateTime> runAt(Pattern folderName, Path folder) {
        Matcher matcher = folderName.matcher(folder.getFileName().toString());
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            return Optional.of(LocalDateTime.parse(matcher.group(1), RUN_AT));
        } catch (DateTimeParseException e) {
            return Optional.empty();
        }
    }

    private static RankingSnapshotFile read(Path folder, String filename, int maxBytes) {
        try (InputStream in = Files.newInputStream(folder.resolve(filename), LinkOption.NOFOLLOW_LINKS)) {
            return new RankingSnapshotFile(folder.getFileName().toString(), filename, in.readNBytes(maxBytes + 1));
        } catch (IOException e) {
            throw new UncheckedIOException("순위 CSV를 읽지 못했습니다: " + folder.resolve(filename), e);
        }
    }
}
