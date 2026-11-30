package com.trendizm.backend.global.config;

import java.time.Clock;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * 현재 시각을 주는 Clock. 시각을 비교하는 로직(예: 비밀번호를 바꾼 시각과 로그인 시각 비교)에 주입해 쓴다.
 * 테스트에서는 고정된 Clock으로 바꿔 시간에 따라 달라지는 동작을 확인할 수 있다.
 */
@Configuration
public class ClockConfig {

    @Bean
    public Clock clock() {
        return Clock.systemUTC();
    }
}
