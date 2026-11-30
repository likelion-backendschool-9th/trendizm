package com.trendizm.backend.auth.adapter.in.web.dto;

import jakarta.validation.Constraint;
import jakarta.validation.ConstraintValidator;
import jakarta.validation.ConstraintValidatorContext;
import jakarta.validation.Payload;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import java.nio.charset.StandardCharsets;

/**
 * 새로 저장할 비밀번호가 BCrypt로 암호화할 수 있는 길이(UTF-8 72바이트 이하)인지.
 * BCryptPasswordEncoder.encode는 72바이트를 넘으면 예외를 던져 500이 되므로 요청 단계에서 400으로 막는다.
 * 글자 수(@Size 64자)만으로는 부족하다. 한글은 한 글자가 3바이트라 25자부터 넘는다.
 * 비교(matches)는 72바이트를 넘으면 예외 없이 false라서 로그인·현재 비밀번호 확인에는 붙이지 않는다.
 * 빈 값은 @NotBlank가 검사한다.
 */
@Documented
@Constraint(validatedBy = BcryptPassword.Validator.class)
@Target({ElementType.FIELD, ElementType.PARAMETER})
@Retention(RetentionPolicy.RUNTIME)
public @interface BcryptPassword {

    int MAX_BYTES = 72;

    String message() default "비밀번호가 너무 깁니다. 한글은 한 글자가 3바이트라 24자까지 쓸 수 있습니다(최대 72바이트).";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};

    class Validator implements ConstraintValidator<BcryptPassword, String> {
        @Override
        public boolean isValid(String value, ConstraintValidatorContext context) {
            return value == null || value.getBytes(StandardCharsets.UTF_8).length <= MAX_BYTES;
        }
    }
}
