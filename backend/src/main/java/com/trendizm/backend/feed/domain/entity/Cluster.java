package com.trendizm.backend.feed.domain.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.ColumnDefault;

/**
 * clusters 테이블. 영상의 요소(클러스터). 피드 수집 때 Gemini가 영상을 보고 뽑은 요소 이름이다
 * (예: 맛집, 방어회, 청주). 플랫폼 추천 알고리즘이 영상마다 붙이는 내부 태그를 흉내 낸다. 해시태그가 아니다.
 * 이름이 같은 클러스터는 하나만 둔다(name unique). 영상과는 feed_clusters로 이어진다(FeedCluster).
 * 이름은 바꾸지 않는다. 회원 취향과 이름이 같은지 보는 데 쓴다.
 */
@Entity
@Table(name = "clusters",
        uniqueConstraints = @UniqueConstraint(name = "uk_clusters_name", columnNames = "name"))
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Cluster {

    /** 이름 최대 길이 (칼럼 varchar(50)) */
    public static final int NAME_MAX_LENGTH = 50;

    /** 이름에서 지우는 제어 문자(줄바꿈·탭 포함). PostgreSQL은 NULL 문자를 varchar에 저장하지 못한다 */
    private static final Pattern CONTROL = Pattern.compile("\\p{Cc}");

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = NAME_MAX_LENGTH)
    private String name;

    /** 모든 사람(비로그인 포함)의 피드 목록에 보여 줄 클러스터면 true. 새로 만든 클러스터는 false다 */
    @Column(name = "public", nullable = false)
    @ColumnDefault("false")
    private boolean isPublic;

    private Cluster(String name) {
        this.name = normalizeName(name)
                .orElseThrow(() -> new IllegalArgumentException("클러스터 이름이 비어 있거나 "
                        + NAME_MAX_LENGTH + "자를 넘습니다: " + name));
        this.isPublic = false;
    }

    /** 비공개(public false)로 만든다. 이름은 normalizeName으로 다듬고, 쓸 수 없는 이름이면 IllegalArgumentException */
    public static Cluster create(String name) {
        return new Cluster(name);
    }

    /** 공개로 바꾼다. 모든 사람의 피드 목록에 이 클러스터의 피드가 나온다 */
    public void open() {
        this.isPublic = true;
    }

    /** 비공개로 바꾼다 */
    public void close() {
        this.isPublic = false;
    }

    /**
     * 저장할 이름. 제어 문자를 지우고 앞뒤 공백만 지운다. 가운데 공백, #, 대소문자는 그대로 둔다(영상 요소 이름이지 해시태그가 아니다).
     * 비어 있거나 NAME_MAX_LENGTH자(코드 포인트)를 넘으면 empty. 자르지 않는다. 잘린 이름은 다른 뜻이 될 수 있다
     */
    public static Optional<String> normalizeName(String name) {
        if (name == null) {
            return Optional.empty();
        }
        String cleaned = CONTROL.matcher(name).replaceAll("").strip();
        if (cleaned.isEmpty() || cleaned.codePointCount(0, cleaned.length()) > NAME_MAX_LENGTH) {
            return Optional.empty();
        }
        return Optional.of(cleaned);
    }
}
