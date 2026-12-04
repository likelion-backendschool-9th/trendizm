package com.trendizm.backend.ranking.application.port.in.lib;

import java.sql.SQLException;
import org.springframework.dao.DataIntegrityViolationException;

/**
 * DB 제약 위반 중 UNIQUE 위반인지 가린다. Spring은 UNIQUE와 NOT NULL 위반을 같은 DataIntegrityViolationException으로 바꾸므로
 * 원인 중 JDBC 예외의 SQLState(23505, PostgreSQL·H2 공통)로 구분한다.
 * 쓰는 곳: 순위 CSV 업로드·카테고리 적용(RankingServiceImpl), 편집판 저장·새 수집분(RankingEditServiceImpl)
 */
public final class UniqueViolations {

    /** SQLState: UNIQUE 위반 */
    private static final String UNIQUE_VIOLATION = "23505";

    private UniqueViolations() {
    }

    public static boolean isUniqueViolation(DataIntegrityViolationException e) {
        for (Throwable cause = e; cause != null; cause = cause.getCause()) {
            if (cause instanceof SQLException sqlException) {
                return UNIQUE_VIOLATION.equals(sqlException.getSQLState());
            }
        }
        return false;
    }
}
