package com.trendizm.backend.ranking.application.port.out.external;

/**
 * RankingSnapshotFiles.findLatest의 결과. folder는 수집 결과 폴더 이름(예: ranking_instagram_20261201_111323),
 * filename은 CSV 파일 이름(예: ranking_instagram.csv), content는 파일 내용(읽은 만큼)이다.
 */
public record RankingSnapshotFile(String folder, String filename, byte[] content) {
}
