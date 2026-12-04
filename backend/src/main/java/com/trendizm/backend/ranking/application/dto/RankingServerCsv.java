package com.trendizm.backend.ranking.application.dto;

/**
 * 서버에 남은 가장 최근 순위 CSV (GET /api/admin/rankings/server). 저장하지 않은 원본이다.
 * - folder: 수집 결과 폴더 이름. 예: ranking_instagram_20261201_111323
 * - filename: CSV 파일 이름. 예: ranking_instagram.csv
 * - csv: 파일 내용(UTF-8). 화면은 이 내용을 파일로 만들어 POST /api/admin/rankings로 올린다
 * 엔티티 하나로 만드는 응답이 아니라서 XxxResponse.from(entity) 규칙(ArchitectureTest) 대상이 아니도록 이름을 Response로 끝내지 않는다.
 */
public record RankingServerCsv(String folder, String filename, String csv) {
}
