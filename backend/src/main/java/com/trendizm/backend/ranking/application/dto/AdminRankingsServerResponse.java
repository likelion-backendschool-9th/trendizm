package com.trendizm.backend.ranking.application.dto;

/**
 * 서버에 남은 가장 최근 순위 CSV (GET /api/admin/rankings/server). 저장하지 않은 원본이다.
 * - folder: 수집 결과 폴더 이름. 예: ranking_instagram_20261201_111323
 * - filename: CSV 파일 이름. 예: ranking_instagram.csv
 * - csv: 파일 내용(UTF-8). 화면은 이 내용을 파일로 만들어 POST /api/admin/rankings로 올린다
 * 엔티티를 참조하지 않는 묶음 응답이라 from(entity) 없이 생성자로 만든다.
 */
public record AdminRankingsServerResponse(String folder, String filename, String csv) {
}
