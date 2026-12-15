package com.trendizm.backend.lookup.application.dto.command;

import com.trendizm.backend.lookup.application.port.MemeSite;
import com.trendizm.backend.lookup.application.port.MemeSort;

/**
 * 문서 목록 조건.
 *
 * @param keyword 단어에 들어간 글자. null이거나 비면 거르지 않는다
 * @param page 0부터
 */
public record MemeListQuery(String keyword, MemeSite site, MemeSort sort, int page, int size) {
}
