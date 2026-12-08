package com.trendizm.backend.feed.application.port.in.lib;

import java.time.DateTimeException;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * 피드 목록의 커서. 두 목록(개인화, 공개)에서 마지막으로 보여 준 피드의 정렬 값을 담는다. 아직 보여 주지 않은 목록은 null이다.
 * 글자 그대로 쓴다(Base64 등으로 감싸지 않는다). 주소에 그대로 넣을 수 있는 글자(숫자, p, o, _, ., -)만 쓴다.
 * 형식: p{점수}_{게시일}_{id}.o{게시일}_{id}. 아직 보여 주지 않은 목록은 p- 또는 o-. 게시일은 1970-01-01T00:00부터 지난 마이크로초다
 * (DB 시각 정밀도가 마이크로초라 같은 값으로 다시 비교할 수 있다). 예: p9500_1764990000000000_42.o-
 */
public record FeedCursor(PersonalKey personal, OpenKey open) {

    /** 개인화 목록에서 마지막으로 보여 준 피드: 점수, 정렬용 게시일(Feed.getSortPublishedAt), id */
    public record PersonalKey(long score, LocalDateTime publishedAt, long id) {
    }

    /** 공개 목록에서 마지막으로 보여 준 피드: 정렬용 게시일(Feed.getSortPublishedAt), id */
    public record OpenKey(LocalDateTime publishedAt, long id) {
    }

    public static final FeedCursor FIRST = new FeedCursor(null, null);

    private static final LocalDateTime EPOCH = LocalDateTime.of(1970, 1, 1, 0, 0);
    private static final Pattern FORMAT = Pattern.compile(
            "^p(?:-|(\\d{1,19})_(-?\\d{1,19})_(\\d{1,19}))\\.o(?:-|(-?\\d{1,19})_(\\d{1,19}))$");

    /** null이면 FIRST. 형식이 틀리거나 값이 범위를 넘으면 empty */
    public static Optional<FeedCursor> parse(String text) {
        if (text == null) {
            return Optional.of(FIRST);
        }
        Matcher matcher = FORMAT.matcher(text);
        if (!matcher.matches()) {
            return Optional.empty();
        }
        try {
            PersonalKey personal = matcher.group(1) == null ? null : new PersonalKey(
                    Long.parseLong(matcher.group(1)), time(matcher.group(2)), Long.parseLong(matcher.group(3)));
            OpenKey open = matcher.group(4) == null ? null
                    : new OpenKey(time(matcher.group(4)), Long.parseLong(matcher.group(5)));
            return Optional.of(new FeedCursor(personal, open));
        } catch (NumberFormatException | DateTimeException | ArithmeticException e) {
            return Optional.empty();
        }
    }

    public String format() {
        String p = personal == null ? "-"
                : personal.score() + "_" + micros(personal.publishedAt()) + "_" + personal.id();
        String o = open == null ? "-" : micros(open.publishedAt()) + "_" + open.id();
        return "p" + p + ".o" + o;
    }

    private static LocalDateTime time(String micros) {
        return EPOCH.plus(Long.parseLong(micros), ChronoUnit.MICROS);
    }

    private static long micros(LocalDateTime time) {
        return ChronoUnit.MICROS.between(EPOCH, time);
    }
}
