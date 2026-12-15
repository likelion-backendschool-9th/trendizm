package com.trendizm.backend.ranking.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.ranking.adapter.out.storage.LocalRankingSnapshotFiles;
import com.trendizm.backend.ranking.application.dto.AdminRankingsServerResponse;
import com.trendizm.backend.ranking.application.exception.RankingErrorCode;
import com.trendizm.backend.ranking.application.port.in.RankingServiceImpl;
import com.trendizm.backend.ranking.application.port.out.RankingLinkRepository;
import com.trendizm.backend.ranking.application.port.out.RankingRepository;
import com.trendizm.backend.ranking.application.port.out.RankingTabRepository;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

/**
 * 서버의 순위 CSV 가져오기(RankingService.getServerCsv). 수집 결과 폴더는 임시 폴더이고 실제 python/cache는 읽지 않는다.
 * DB를 쓰지 않아 Spring 없이 서비스와 폴더 어댑터(LocalRankingSnapshotFiles)를 직접 만든다.
 * (@SpringBootTest로 설정을 하나 더 띄우면, 테스트 설정이 많아져 Spring이 오래된 설정을 닫을 때 create-drop이
 * 같은 메모리 DB의 테이블을 지워 다른 테스트가 깨진다)
 */
class RankingServerCsvTest {

    /** Python 폴더 자리. 수집 결과는 그 아래 cache/에 만든다 */
    @TempDir
    Path python;

    @Test
    @DisplayName("가장 최근 수집 결과 폴더의 CSV를 폴더 이름·파일 이름과 함께 UTF-8 글자로 준다. 맨 앞 BOM은 그대로 둔다")
    void 가장_최근_CSV() throws IOException {
        String latest = "﻿platform,category\nyoutube,챌린지\n";
        csv("ranking_youtube_20261130_132608", "ranking_youtube.csv", "old".getBytes(StandardCharsets.UTF_8));
        csv("ranking_youtube_20261201_110933", "ranking_youtube.csv", latest.getBytes(StandardCharsets.UTF_8));

        AdminRankingsServerResponse result = service().getServerCsv("youtube");

        assertThat(result.folder()).isEqualTo("ranking_youtube_20261201_110933");
        assertThat(result.filename()).isEqualTo("ranking_youtube.csv");
        assertThat(result.csv()).isEqualTo(latest);
    }

    @Test
    @DisplayName("없는 플랫폼이면 404 RANKING_PLATFORM_NOT_FOUND, 수집 결과 폴더가 없으면 404 RANKING_SERVER_CSV_NOT_FOUND")
    void 찾지_못함() {
        assertThatThrownBy(() -> service().getServerCsv("naver"))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(RankingErrorCode.RANKING_PLATFORM_NOT_FOUND));
        assertThatThrownBy(() -> service().getServerCsv("tiktok"))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(RankingErrorCode.RANKING_SERVER_CSV_NOT_FOUND));
    }

    @Test
    @DisplayName("업로드 한도(5MB)보다 크면 413 RANKING_CSV_TOO_LARGE")
    void 너무_큼() throws IOException {
        csv("ranking_threads_20261201_110933", "ranking_threads.csv", new byte[5 * 1024 * 1024 + 1]);

        assertThatThrownBy(() -> service().getServerCsv("threads"))
                .isInstanceOfSatisfying(BusinessException.class, e ->
                        assertThat(e.getErrorCode()).isEqualTo(RankingErrorCode.RANKING_CSV_TOO_LARGE));
    }

    private RankingServiceImpl service() {
        return new RankingServiceImpl(mock(RankingRepository.class), mock(RankingTabRepository.class),
                mock(RankingLinkRepository.class), new LocalRankingSnapshotFiles(python.toString()));
    }

    private void csv(String folder, String filename, byte[] content) throws IOException {
        Path dir = Files.createDirectories(python.resolve("cache").resolve(folder));
        Files.write(dir.resolve(filename), content);
    }
}
