package com.trendizm.backend.accuse.application;

import static org.assertj.core.api.Assertions.assertThat;

import com.trendizm.backend.accuse.application.dto.command.CreateAccuseCommand;
import com.trendizm.backend.accuse.application.event.AccuseThresholdReachedEvent;
import com.trendizm.backend.accuse.application.port.AccuseService;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.event.ApplicationEvents;
import org.springframework.test.context.event.RecordApplicationEvents;
import org.springframework.transaction.annotation.Transactional;

/** 기준 수는 테스트 설정의 trendizm.accuse.threshold=3 */
@SpringBootTest
@Transactional
@RecordApplicationEvents
class AccuseThresholdTest {

    private static final String TARGET = "memes";
    private static final Long OWNER = 99L;

    @Autowired
    private AccuseService accuseService;

    @Autowired
    private ApplicationEvents events;

    private void accuse(String target, Long targetId, Long userId) {
        accuseService.accuseLookupMeme(new CreateAccuseCommand(target, targetId, OWNER, userId, "hate", null));
    }

    private List<AccuseThresholdReachedEvent> reached() {
        return events.stream(AccuseThresholdReachedEvent.class).toList();
    }

    @Test
    @DisplayName("대기 신고가 기준 수(3)에 처음 닿을 때 한 번만 이벤트를 발행하고, 대상·작성자·신고 수를 담는다")
    void 기준_수_도달() {
        accuse(TARGET, 10L, 1L);
        accuse(TARGET, 10L, 2L);
        assertThat(reached()).isEmpty();

        accuse(TARGET, 10L, 3L);
        assertThat(reached()).containsExactly(new AccuseThresholdReachedEvent(TARGET, 10L, OWNER, 3));

        accuse(TARGET, 10L, 4L);
        assertThat(reached()).hasSize(1);
    }

    @Test
    @DisplayName("관리자가 처리해 신고가 닫히면 0부터 다시 세고, 다시 기준 수에 닿으면 또 발행한다")
    void 처리_뒤_다시_셈() {
        for (long user = 1; user <= 3; user++) {
            accuse(TARGET, 10L, user);
        }
        accuseService.closeOpenAccuses(TARGET, 10L, "hidden");

        accuse(TARGET, 10L, 4L);
        accuse(TARGET, 10L, 5L);
        assertThat(reached()).hasSize(1);

        accuse(TARGET, 10L, 6L);
        assertThat(reached()).hasSize(2);
    }

    @Test
    @DisplayName("대상(target, targetId)마다 따로 센다. 다른 도메인의 신고도 같은 기준으로 발행한다")
    void 대상별_집계() {
        accuse(TARGET, 10L, 1L);
        accuse(TARGET, 11L, 2L);
        accuse("meme_comments", 10L, 3L);
        accuse("items", 10L, 4L);
        assertThat(reached()).isEmpty();

        accuse("items", 10L, 5L);
        accuse("items", 10L, 6L);
        assertThat(reached()).extracting(AccuseThresholdReachedEvent::target).containsExactly("items");
    }
}
