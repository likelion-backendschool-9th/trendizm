package com.trendizm.backend.global.validation;

/**
 * 닉네임 형식 검사(@Pattern)에 쓰는 정규식. 가입(SignupRequest)과 내 정보 수정(UpdateProfileRequest)이 같이 쓴다.
 * 자바 정규식의 \s는 ASCII 공백(스페이스·탭·줄바꿈)만 보므로 ^\S+$로는 전각 공백(U+3000)·줄바꿈 없는 공백(U+00A0)이
 * 통과하고, 서비스의 strip()이 그걸 지워 빈 닉네임이 저장된다. 그래서 공백과 보이지 않는 문자를 직접 막는다.
 * - \s, \p{Z}: ASCII 공백과 유니코드 공백·구분자(U+3000, U+00A0, U+2028 등)
 * - \p{Cc}, \p{Cf}: 제어 문자, 서식 문자(폭 없는 공백 U+200B, BOM 등)
 * - U+115F, U+1160, U+3164, U+FFA0: 한글 채움 문자(투명 닉네임에 자주 쓰임), U+2800: 점자 빈칸
 */
public final class NicknamePattern {

    public static final String REGEXP = "^[^\\s\\p{Z}\\p{Cc}\\p{Cf}\\u115F\\u1160\\u3164\\uFFA0\\u2800]+$";

    public static final String MESSAGE = "닉네임에는 공백이나 보이지 않는 문자를 넣을 수 없습니다.";

    private NicknamePattern() {
    }
}
