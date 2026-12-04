package com.trendizm.backend.member.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.CommonErrorCode;
import com.trendizm.backend.member.application.dto.FurtherOptionInfo;
import com.trendizm.backend.member.application.dto.FurtherQuestionInfo;
import com.trendizm.backend.member.application.dto.MemberFurtherInfo;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberFurtherService;
import com.trendizm.backend.member.application.port.out.FurtherQuestionOptionRepository;
import com.trendizm.backend.member.application.port.out.FurtherQuestionRepository;
import com.trendizm.backend.member.application.port.out.MemberFurtherAnswerRepository;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.FurtherQuestionCatalog;
import com.trendizm.backend.member.domain.entity.FurtherQuestion;
import com.trendizm.backend.member.domain.entity.FurtherQuestionOption;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.entity.MemberFurtherAnswer;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberFurtherServiceImpl implements MemberFurtherService {

    private final MemberRepository memberRepository;
    private final FurtherQuestionRepository questionRepository;
    private final FurtherQuestionOptionRepository optionRepository;
    private final MemberFurtherAnswerRepository answerRepository;

    @Override
    public MemberFurtherInfo getFurther(Long memberId) {
        requireActive(memberRepository.findById(memberId).orElse(null));
        return toInfo(memberId);
    }

    @Override
    @Transactional
    public MemberFurtherInfo saveFurther(Long memberId, Collection<Long> optionIds) {
        // 회원을 잠가서, 같은 회원의 저장이 겹쳐도(완료를 두 번 누름) 지우기·넣기가 차례로 일어나게 한다
        requireActive(memberRepository.findByIdForUpdate(memberId).orElse(null));
        Set<Long> ids = new LinkedHashSet<>(optionIds);
        List<FurtherQuestionOption> options = optionRepository.findAllById(ids);
        if (options.size() != ids.size()) {
            throw new BusinessException(MemberErrorCode.MEMBER_INVALID_FURTHER_ANSWER);
        }
        Map<Long, FurtherQuestion> questions = questionRepository.findAllByOrderBySortOrderAsc().stream()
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
        // 전에 저장한 답과 비교해서 빠진 답만 지우고 새로 고른 답만 넣는다(그대로인 답은 건드리지 않는다)
        Set<Long> current = answerRepository.findByUserId(memberId).stream()
                .map(MemberFurtherAnswer::getOptionId)
                .collect(Collectors.toSet());
        List<Long> removed = current.stream().filter(id -> !ids.contains(id)).toList();
        if (!removed.isEmpty()) {
            answerRepository.deleteByUserIdAndOptionIdIn(memberId, removed);
        }
        answerRepository.saveAll(ids.stream()
                .filter(id -> !current.contains(id))
                .map(optionId -> MemberFurtherAnswer.create(memberId, optionId))
                .toList());
        return toInfo(memberId);
    }

    @Override
    @Transactional
    public void initQuestionsIfEmpty() {
        if (questionRepository.count() > 0) {
            return;
        }
        List<FurtherQuestionCatalog.Question> catalog = FurtherQuestionCatalog.QUESTIONS;
        for (int i = 0; i < catalog.size(); i++) {
            FurtherQuestionCatalog.Question source = catalog.get(i);
            FurtherQuestion question = questionRepository.save(FurtherQuestion.create(source.code(), source.title(),
                    source.hint(), source.multiple(), source.minSelect(), i));
            List<String> labels = source.options();
            for (int j = 0; j < labels.size(); j++) {
                String label = labels.get(j);
                optionRepository.save(FurtherQuestionOption.create(question.getId(), label,
                        Objects.equals(label, source.noAnswer()), j));
            }
        }
    }

    private MemberFurtherInfo toInfo(Long memberId) {
        Map<Long, List<FurtherOptionInfo>> optionsByQuestion = optionRepository
                .findAllByOrderByQuestionIdAscSortOrderAsc().stream()
                .collect(Collectors.groupingBy(FurtherQuestionOption::getQuestionId,
                        Collectors.mapping(option -> new FurtherOptionInfo(option.getId(), option.getLabel()),
                                Collectors.toList())));
        List<FurtherQuestionInfo> questions = questionRepository.findAllByOrderBySortOrderAsc().stream()
                .map(question -> new FurtherQuestionInfo(question.getCode(), question.getTitle(), question.getHint(),
                        question.isMultiple(), question.getMinSelect(),
                        optionsByQuestion.getOrDefault(question.getId(), List.of())))
                .toList();
        List<Long> selected = answerRepository.findByUserId(memberId).stream()
                .map(MemberFurtherAnswer::getOptionId)
                .sorted()
                .toList();
        return new MemberFurtherInfo(questions, selected);
    }

    private static void requireActive(Member member) {
        if (member == null || member.isWithdrawn()) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
    }
}
