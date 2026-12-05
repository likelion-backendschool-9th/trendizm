package com.trendizm.backend.auth.application.port.in;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

/** 메일 요청 IP별 제한에 쓰는 IP 값(EmailVerificationServiceImpl.validIp) */
class MailIpLimitTest {

    @Test
    @DisplayName("IPv4는 그대로, IPv6는 /64 대역, IPv4가 들어간 IPv6는 IPv4로 본다")
    void IP_정규화() {
        assertThat(EmailVerificationServiceImpl.validIp(" 203.0.113.7 ")).isEqualTo("203.0.113.7");
        assertThat(EmailVerificationServiceImpl.validIp("2001:db8:1:2::1")).isEqualTo("20010db800010002::/64");
        assertThat(EmailVerificationServiceImpl.validIp("::ffff:203.0.113.7")).isEqualTo("203.0.113.7");
    }

    @Test
    @DisplayName("IP가 아니면 null이다. 이름(16진수 글자만 있는 cafe 등)을 DNS로 찾거나 줄인 IPv4를 다른 주소로 읽지 않는다")
    void IP가_아니면_null() {
        assertThat(EmailVerificationServiceImpl.validIp(null)).isNull();
        assertThat(EmailVerificationServiceImpl.validIp("")).isNull();
        assertThat(EmailVerificationServiceImpl.validIp("cafe")).isNull();
        assertThat(EmailVerificationServiceImpl.validIp("bad.cafe")).isNull();
        assertThat(EmailVerificationServiceImpl.validIp("1")).isNull();
        assertThat(EmailVerificationServiceImpl.validIp("1.2.3")).isNull();
        assertThat(EmailVerificationServiceImpl.validIp("256.1.1.1")).isNull();
        assertThat(EmailVerificationServiceImpl.validIp("bad:cafe")).isNull();
        assertThat(EmailVerificationServiceImpl.validIp("not an ip")).isNull();
    }
}
