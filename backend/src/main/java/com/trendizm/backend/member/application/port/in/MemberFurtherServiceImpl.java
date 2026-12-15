package com.trendizm.backend.member.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.CommonErrorCode;
import com.trendizm.backend.member.application.dto.FurtherOptionResponse;
import com.trendizm.backend.member.application.dto.FurtherQuestionResponse;
import com.trendizm.backend.member.application.dto.MembersMeFurtherResponse;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.out.FurtherQuestionOptionRepository;
import com.trendizm.backend.member.application.port.out.FurtherQuestionRepository;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.application.port.out.UserProfileAttributeRepository;
import com.trendizm.backend.member.application.port.out.UserProfileValueRepository;
import com.trendizm.backend.member.domain.entity.FurtherQuestion;
import com.trendizm.backend.member.domain.entity.FurtherQuestionOption;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.entity.UserProfileAttribute;
import com.trendizm.backend.member.domain.entity.UserProfileValue;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 사용자화 정보. 화면은 선택지 id로 주고받고, 회원 정보에는 "항목(질문 code) = 값(선택지 이름)"으로 저장한다.
 * 질문 테이블과 회원 정보 테이블은 연결하지 않는다. 이 클래스가 질문 code ↔ 항목 이름, 선택지 이름 ↔ 값 글자로 맞춰 준다.
 * - "응답하지 않음"류(no_answer) 선택지는 값으로 저장하지 않는다. 저장하면 나중에 그 선택지 이름을 바꿨을 때
 *   다른 도메인이 "선택 안 함"을 실제 값으로 받는다.
 * - 다시 저장할 때 지우는 값은 "지금 질문의 선택지 이름과 같은 값" 중 이번에 고르지 않은 것뿐이다.
 *   선택지 이름이 바뀌어 화면에 보이지 않는 옛 값은 화면이 고칠 수 없으므로 그대로 둔다(다른 질문만 고쳐 저장해도 지워지지 않게).
 * - 질문·선택지·회원 정보 항목은 db/further-questions.sql로 DB에 직접 넣는다(운영은 배포 뒤 한 번). 저장 중에는 항목을 만들지 않는다.
 *   두 회원의 첫 저장이 겹치면 같은 항목을 동시에 만들다 unique에 막히기 때문이다. 항목이 없는 질문의 답은 저장하지 않고 로그를 남긴다.
 */
@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberFurtherServiceImpl implements MemberFurtherService {

    private final MemberRepository memberRepository;
    private final FurtherQuestionRepository questionRepository;
    private final FurtherQuestionOptionRepository optionRepository;
    private final UserProfileAttributeRepository attributeRepository;
    private final UserProfileValueRepository valueRepository;

    @Override
    public MembersMeFurtherResponse getFurther(Long memberId) {
        requireActive(memberRepository.findById(memberId).orElse(null));
        return toInfo(memberId);
    }

    @Override
    @Transactional
    public MembersMeFurtherResponse saveFurther(Long memberId, Collection<Long> optionIds) {
        // 회원을 잠가서, 같은 회원의 저장이 겹쳐도(완료를 두 번 누름) 지우기·넣기가 차례로 일어나게 한다
        requireActive(memberRepository.findByIdForUpdate(memberId).orElse(null));
        Set<Long> ids = new LinkedHashSet<>(optionIds);
        List<FurtherQuestionOption> options = optionRepository.findAllById(ids);
        if (options.size() != ids.size()) {
            throw new BusinessException(MemberErrorCode.MEMBER_INVALID_FURTHER_ANSWER);
        }
        List<FurtherQuestion> allQuestions = questionRepository.findAllByOrderBySortOrderAsc();
        Map<Long, FurtherQuestion> questions = allQuestions.stream()
                .collect(Collectors.toMap(FurtherQuestion::getId, Function.identity()));
        Map<Long, Long> countsByQuestion = options.stream()
                .collect(Collectors.groupingBy(FurtherQuestionOption::getQuestionId, Collectors.counting()));
        boolean tooMany = countsByQuestion.entrySet().stream().anyMatch(entry -> {
            FurtherQuestion question = questions.get(entry.getKey());
            return question == null || (!question.isMultiple() && entry.getValue() > 1);
        });
        if (tooMany) {
            throw new BusinessException(MemberErrorCode.MEMBER_INVALID_FURTHER_ANSWER);
        }

        Map<String, Long> attributeIds = attributeRepository.findAll().stream()
                .collect(Collectors.toMap(UserProfileAttribute::getAttribute, UserProfileAttribute::getId));
        // 저장할 값: (항목 id, 선택지 이름). "응답하지 않음"류는 값이 아니라 빼고, 항목이 없는 질문의 답도 뺀다
        Set<ProfileKey> wanted = new LinkedHashSet<>();
        for (FurtherQuestionOption option : options) {
            String code = questions.get(option.getQuestionId()).getCode();
            Long attributeId = attributeIds.get(code);
            if (attributeId == null) {
                log.warn("회원 정보 항목이 없는 질문의 답은 저장하지 않음 code={} (user_profile_attributes에 같은 이름을 넣어야 한다)", code);
            } else if (!option.isNoAnswer()) {
                wanted.add(new ProfileKey(attributeId, option.getLabel()));
            }
        }
        // 화면이 고칠 수 있는 값: 지금 질문의 선택지 이름과 같은 값
        Set<ProfileKey> editable = optionRepository.findAllByOrderByQuestionIdAscSortOrderAsc().stream()
                .filter(option -> questions.containsKey(option.getQuestionId()))
                .map(option -> new ProfileKey(attributeIds.get(questions.get(option.getQuestionId()).getCode()),
                        option.getLabel()))
                .filter(key -> key.attributeId() != null)
                .collect(Collectors.toSet());
        List<UserProfileValue> current = valueRepository.findByUserId(memberId);
        // 화면이 고칠 수 있는 값 중 이번에 고르지 않은 것만 지우고 새로 고른 것만 넣는다(그대로인 값은 건드리지 않는다)
        List<Long> removed = current.stream()
                .filter(value -> editable.contains(ProfileKey.of(value)) && !wanted.contains(ProfileKey.of(value)))
                .map(UserProfileValue::getId)
                .toList();
        if (!removed.isEmpty()) {
            valueRepository.deleteByIdIn(removed);
        }
        Set<ProfileKey> kept = current.stream().map(ProfileKey::of).collect(Collectors.toSet());
        valueRepository.saveAll(wanted.stream()
                .filter(key -> !kept.contains(key))
                .map(key -> UserProfileValue.create(memberId, key.attributeId(), key.value()))
                .toList());
        return toInfo(memberId);
    }

    private MembersMeFurtherResponse toInfo(Long memberId) {
        List<FurtherQuestionOption> allOptions = optionRepository.findAllByOrderByQuestionIdAscSortOrderAsc();
        Map<Long, List<FurtherQuestionOption>> optionsByQuestion = allOptions.stream()
                .collect(Collectors.groupingBy(FurtherQuestionOption::getQuestionId));
        List<FurtherQuestion> allQuestions = questionRepository.findAllByOrderBySortOrderAsc();
        List<FurtherQuestionResponse> questions = allQuestions.stream()
                .map(question -> new FurtherQuestionResponse(question.getCode(), question.getTitle(), question.getHint(),
                        question.isMultiple(), question.getMinSelect(),
                        optionsByQuestion.getOrDefault(question.getId(), List.of()).stream()
                                .map(option -> new FurtherOptionResponse(option.getId(), option.getLabel()))
                                .toList()))
                .toList();

        // 저장된 값(항목 이름, 값 글자)과 이름이 같은 선택지를 고른 것으로 본다
        Map<Long, String> attributeNames = attributeRepository.findAll().stream()
                .collect(Collectors.toMap(UserProfileAttribute::getId, UserProfileAttribute::getAttribute));
        Set<String> saved = valueRepository.findByUserId(memberId).stream()
                .map(value -> attributeNames.get(value.getAttributeId()) + "\u0000" + value.getValue())
                .collect(Collectors.toSet());
        List<Long> selected = allQuestions.stream()
                .flatMap(question -> optionsByQuestion.getOrDefault(question.getId(), List.of()).stream()
                        .filter(option -> saved.contains(question.getCode() + "\u0000" + option.getLabel())))
                .map(FurtherQuestionOption::getId)
                .sorted()
                .toList();
        return new MembersMeFurtherResponse(questions, selected);
    }

    private static void requireActive(Member member) {
        if (member == null || member.isWithdrawn()) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
    }

    /** 회원 값 하나를 비교할 때 쓰는 열쇠 (항목 id, 값 글자) */
    private record ProfileKey(Long attributeId, String value) {

        static ProfileKey of(UserProfileValue value) {
            return new ProfileKey(value.getAttributeId(), value.getValue());
        }
    }
}
