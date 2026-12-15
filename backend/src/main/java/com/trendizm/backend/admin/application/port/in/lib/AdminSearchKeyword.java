package com.trendizm.backend.admin.application.port.in.lib;

import java.util.regex.Pattern;

/**
 * 관리자 목록 검색어 다듬기(#199). 다른 도메인의 관리자 조회에 넘기기 전에 앞뒤의 보이지 않는 글자를 지운다.
 * String.strip()은 줄바꿈 없는 공백(NBSP, U+00A0)·폭 없는 공백(U+200B)·BOM(U+FEFF)을 공백으로 보지 않아서,
 * 웹 페이지에서 제목을 복사해 붙이면 앞뒤에 남아 검색 결과가 비어 나온다.
 * 지우는 것: 공백(\s), 유니코드 공백류(\p{Z}: NBSP, U+202F, 전각 공백 등), 제어 문자(\p{Cc}), 서식 문자(\p{Cf}: 폭 없는 공백, BOM 등),
 * 한글 채움 문자(ㅤ U+3164 등, 투명 닉네임에 자주 쓰임), 점자 빈칸(U+2800). 가운데 글자는 그대로 둔다.
 * TextPattern.HAS_VISIBLE이 보이지 않는 글자로 보는 것과 같은 목록이다.
 * NFKC 같은 정규화는 하지 않는다. 전각 글자가 반각으로 바뀌어, 저장된 제목을 그대로 찾는 검색이 오히려 어긋날 수 있다.
 * 밈 등록 관리(Meme.normalizeWord)와 회원 관리는 각 도메인이 이미 정규화해서 쓰지 않는다
 */
public final class AdminSearchKeyword {

    /** TextPattern.HAS_VISIBLE이 보이지 않는 글자로 보는 것과 같다 */
    private static final String INVISIBLE = "[\\s\\p{Z}\\p{Cc}\\p{Cf}\\u115F\\u1160\\u3164\\uFFA0\\u2800]";
    private static final Pattern EDGE_BLANKS = Pattern.compile("^" + INVISIBLE + "+|" + INVISIBLE + "+$");

    private AdminSearchKeyword() {
    }

    /** 앞뒤의 보이지 않는 글자를 지운 검색어. null이면 null */
    public static String strip(String keyword) {
        return keyword == null ? null : EDGE_BLANKS.matcher(keyword).replaceAll("");
    }
}
