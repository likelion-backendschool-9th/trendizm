package com.trendizm.backend.ranking.adapter.out.storage;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.ranking.application.port.out.external.RankingSnapshotFile;
import com.trendizm.backend.ranking.domain.enums.Platform;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/** 임시 폴더를 Python 폴더로 보고 그 아래 cache/에 수집 결과 폴더를 만들어 검사한다. 실제 python/cache는 읽지 않는다 */
class LocalRankingSnapshotFilesTest {

    private static final int MAX_BYTES = 1024;

    @TempDir
    Path python;

    @Test
    @DisplayName("이름이 ranking_{platform}_{YYYYMMDD}_{HHmmss}이고 CSV가 있는 폴더 중 날짜·시각이 가장 늦은 폴더의 CSV를 준다")
    void 가장_최근_폴더() throws IOException {
        csv("ranking_instagram_20261123_120414", "ranking_instagram.csv", "old");
        csv("ranking_instagram_20261201_111323", "ranking_instagram.csv", "latest");
        csv("ranking_instagram_20261201_090000", "ranking_instagram.csv", "same day, earlier");
        // 더 늦지만 보지 않는 폴더들
        Files.createDirectories(cache().resolve("ranking_instagram_20261202_000000")); // CSV 없음
        csv("ranking_instagram_20261210_000000_summary", "ranking_instagram.csv", "suffix");
        csv("instagram_keyword_results_20261215_000000_123456", "ranking_instagram.csv", "other name");
        csv("ranking_instagram_20261399_000000", "ranking_instagram.csv", "no such date");
        csv("ranking_instagram_20261220_000000", "ranking_youtube.csv", "other platform file");
        csv("ranking_youtube_20261225_000000", "ranking_youtube.csv", "youtube");
        Files.writeString(cache().resolve("ranking_instagram_20261230_000000"), "file, not folder");

        Optional<RankingSnapshotFile> found = files().findLatest(Platform.instagram, MAX_BYTES);

        assertThat(found).isPresent();
        assertThat(found.get().folder()).isEqualTo("ranking_instagram_20261201_111323");
        assertThat(found.get().filename()).isEqualTo("ranking_instagram.csv");
        assertThat(new String(found.get().content(), StandardCharsets.UTF_8)).isEqualTo("latest");
        assertThat(files().findLatest(Platform.youtube, MAX_BYTES)).get()
                .extracting(RankingSnapshotFile::folder).isEqualTo("ranking_youtube_20261225_000000");
    }

    @Test
    @DisplayName("맞는 폴더가 없거나 수집 결과 폴더 자체가 없으면 empty")
    void 없으면_empty() throws IOException {
        csv("ranking_instagram_20261201_111323_langtest", "ranking_instagram.csv", "suffix");

        assertThat(files().findLatest(Platform.instagram, MAX_BYTES)).isEmpty();
        assertThat(files().findLatest(Platform.x, MAX_BYTES)).isEmpty();
        assertThat(new LocalRankingSnapshotFiles(python.resolve("none").toString()).findLatest(Platform.instagram, MAX_BYTES))
                .isEmpty();
    }

    @Test
    @DisplayName("내용은 maxBytes + 1바이트까지만 읽는다(더 길면 호출한 쪽이 너무 크다고 본다)")
    void 최대_크기까지만_읽음() throws IOException {
        csv("ranking_instagram_20261201_111323", "ranking_instagram.csv", "x".repeat(MAX_BYTES * 3));

        assertThat(files().findLatest(Platform.instagram, MAX_BYTES).orElseThrow().content()).hasSize(MAX_BYTES + 1);
    }

    private LocalRankingSnapshotFiles files() {
        return new LocalRankingSnapshotFiles(python.toString());
    }

    /** Python 폴더 아래 수집 결과 폴더 */
    private Path cache() throws IOException {
        return Files.createDirectories(python.resolve("cache"));
    }

    private void csv(String folder, String filename, String content) throws IOException {
        Path dir = Files.createDirectories(cache().resolve(folder));
        Files.writeString(dir.resolve(filename), content);
    }
}
