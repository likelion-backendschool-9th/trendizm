package com.trendizm.backend.chat.adapter.out.ai;

import com.trendizm.backend.lookup.application.dto.MemeSourceResponse;
import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Consumer;
import java.util.function.Predicate;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import java.util.stream.IntStream;
import lombok.extern.slf4j.Slf4j;

/**
 * 답변 첫 줄의 문서 번호(예: [1,3], 쓴 문서가 없으면 [])를 떼어 내고 나머지만 답변으로 넘긴다.
 * 번호 줄은 조각 여러 개로 나뉘어 올 수 있어서, 번호 줄인지 정해질 때까지만 모아 둔다.
 * AI가 번호 줄 없이 답하면 쓴 문서를 알 수 없으므로 근거 없음으로 본다(쓰지 않은 문서를 근거로 보이지 않게).
 */
@Slf4j
class UsedDocumentReader implements Predicate<String> {

    private static final Pattern NUMBERS = Pattern.compile("^\\s*\\[([\\d,\\s]*)]");
    /** 아직 번호 줄이 될 수 있는 글 */
    private static final Pattern UNFINISHED = Pattern.compile("^\\s*(\\[[\\d,\\s]*)?$");
    /** 번호 줄이 이보다 길면 번호 줄로 보지 않는다 */
    private static final int MAX_LENGTH = 100;

    private final List<MemeSourceResponse> documents;
    private final Consumer<List<MemeSourceResponse>> onUsed;
    private final Predicate<String> onDelta;
    private final StringBuilder head = new StringBuilder();
    private boolean numbersRead;
    private boolean answerStarted;

    UsedDocumentReader(List<MemeSourceResponse> documents, Consumer<List<MemeSourceResponse>> onUsed, Predicate<String> onDelta) {
        this.documents = documents;
        this.onUsed = onUsed;
        this.onDelta = onDelta;
    }

    @Override
    public boolean test(String part) {
        if (numbersRead) {
            return answer(part);
        }
        head.append(part);
        Matcher matcher = NUMBERS.matcher(head);
        if (matcher.find()) {
            numbersRead = true;
            onUsed.accept(used(matcher.group(1)));
            return answer(head.substring(matcher.end()));
        }
        if (head.length() <= MAX_LENGTH && UNFINISHED.matcher(head).find()) {
            return true;
        }
        log.warn("Gemini 답변에 문서 번호 줄이 없어 근거 없음으로 처리 문서 수={}", documents.size());
        numbersRead = true;
        onUsed.accept(List.of());
        return answer(head.toString());
    }

    /** 번호 줄과 답변 사이의 줄바꿈은 넘기지 않는다 */
    private boolean answer(String part) {
        String text = answerStarted ? part : part.stripLeading();
        if (text.isEmpty()) {
            return true;
        }
        answerStarted = true;
        return onDelta.test(text);
    }

    /** 없는 번호는 무시하고, 같은 번호는 한 번만 센다. 순서는 넘겨받은 문서 순서(유사도 높은 순)다 */
    private List<MemeSourceResponse> used(String numbers) {
        Set<String> used = Arrays.stream(numbers.split("[,\\s]+")).collect(Collectors.toSet());
        return IntStream.range(0, documents.size())
                .filter(i -> used.contains(String.valueOf(i + 1)))
                .mapToObj(documents::get)
                .toList();
    }
}
