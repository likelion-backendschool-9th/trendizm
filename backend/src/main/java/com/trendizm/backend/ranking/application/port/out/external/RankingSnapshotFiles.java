package com.trendizm.backend.ranking.application.port.out.external;

import com.trendizm.backend.ranking.domain.enums.Platform;
import java.util.Optional;

/**
 * 수집 파이프라인이 서버에 남긴 순위 CSV를 읽는다. 구현체는 adapter/out/storage/LocalRankingSnapshotFiles.
 * 수집 결과 폴더는 실행할 때마다 새로 생긴다: {폴더}/ranking_{platform}_{YYYYMMDD}_{HHmmss}/ranking_{platform}.csv
 */
public interface RankingSnapshotFiles {

    /**
     * 그 플랫폼의 가장 최근 수집 결과 폴더(이름의 날짜·시각이 가장 늦은 폴더)의 CSV. 맞는 폴더가 없으면 empty.
     * 내용은 maxBytes + 1바이트까지만 읽는다. content가 maxBytes보다 길면 파일이 그보다 크다는 뜻이다
     */
    Optional<RankingSnapshotFile> findLatest(Platform platform, int maxBytes);
}
