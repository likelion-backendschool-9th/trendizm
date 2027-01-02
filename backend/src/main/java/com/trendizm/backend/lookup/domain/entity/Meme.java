package com.trendizm.backend.lookup.domain.entity;

import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.global.entity.BaseCreatedEntity;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.lookup.domain.enums.SourceSite;
import com.trendizm.backend.lookup.domain.vo.SourcePost;
import com.trendizm.backend.lookup.domain.vo.SourceUrl;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import java.text.Normalizer;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import java.util.Optional;
import java.util.regex.Pattern;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.DynamicUpdate;

/**
 * memes 테이블. 단어 + 출처 하나당 문서 하나다.
 * 같은 단어라도 출처마다 쓰임이 다를 수 있어서, 출처가 다르면 문서를 따로 둔다. 출처는 필수다.
 * 출처는 규칙이 있는 커뮤니티 글이면 (source_site, source_subforum, source_post_id)로, 그 밖에는 정규화한 주소(source_url)로 저장한다.
 * 중복은 DB 제약 없이 서비스가 막는다: 같은 단어·출처의 문서를 찾아 있으면 거기에 붙이고, 동시에 만드는 요청은 잠금으로 줄 세운다
 * (MemeInterpretationServiceImpl).
 * 문서는 그 단어·출처로 첫 의견을 쓸 때 함께 만들어진다(MemeInterpretationServiceImpl).
 * 작성자는 다른 도메인(member) 엔티티를 참조하지 않고 id만 저장한다.
 * DynamicUpdate: 변경 감지로 저장할 때 바뀐 칼럼만 UPDATE한다. 비동기로 썸네일을 저장하는 사이
 * 다른 요청이 바꾼 칼럼(숨김 상태 등)을 읽어 둔 옛 값으로 덮어쓰지 않게 한다.
 */
@Entity
@DynamicUpdate
@Table(name = Meme.TABLE_NAME,
        indexes = {
                // 최근 목록·키워드 검색은 created_at·id 내림차순으로 앞의 몇 개만 읽는다. 인덱스가 없으면 요청마다 테이블 전체를 정렬한다
                @Index(name = "idx_memes_created_at", columnList = "createdAt DESC, id DESC"),
                // 같은 단어·출처 글의 문서 찾기(작성·링크로 찾기). 단어만으로 찾을 때(출처 주소)도 앞부분을 쓴다
                @Index(name = "idx_memes_word_source_post", columnList = "word, sourceSite, sourceSubforum, sourcePostId")})
@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Meme extends BaseCreatedEntity {

    /** 테이블 이름. 신고(accuses.target)에도 이 값을 대상 종류로 넘긴다 */
    public static final String TABLE_NAME = "memes";

    /** word 칼럼 길이. normalizeWord로 바꾼 뒤의 길이를 이 값으로 확인한다 */
    public static final int MAX_WORD_LENGTH = 100;

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /**
     * 단어에서 지우는 보이지 않는 문자: 제어 문자(줄바꿈·탭 등), 서식 문자(폭 없는 공백 U+200B, BOM 등),
     * 한글 채움 문자(ㅤ U+3164 등, 투명 닉네임에 자주 쓰임), 점자 빈칸(U+2800)
     */
    private static final Pattern INVISIBLE = Pattern.compile("[\\p{Cc}\\p{Cf}\\u115F\\u1160\\u3164\\uFFA0\\u2800]");

    /** 출처 주소 최대 길이. 칼럼은 text이고, 요청과 SourceUrl.normalize로 바꾼 뒤의 길이를 이 값으로 확인한다 */
    public static final int MAX_SOURCE_URL_LENGTH = 2000;

    /** source_subforum·source_post_id 칼럼 길이 */
    public static final int MAX_SOURCE_ID_LENGTH = 100;

    @Column(nullable = false, length = MAX_WORD_LENGTH)
    private String word;

    /** 출처 사이트. 규칙이 있는 커뮤니티 글이 아니면 null */
    @Enumerated(EnumType.STRING)
    @Column(name = "source_site", length = 30)
    private SourceSite sourceSite;

    /** 출처 게시판 id. 짧은 주소처럼 게시판을 모르면 null */
    @Column(name = "source_subforum", length = MAX_SOURCE_ID_LENGTH)
    private String sourceSubforum;

    /** 출처 글 id */
    @Column(name = "source_post_id", length = MAX_SOURCE_ID_LENGTH)
    private String sourcePostId;

    /**
     * 출처 주소 (동영상·게시물 링크). SourceUrl.normalize로 바꿔 저장한다.
     * 커뮤니티 글(sourceSite가 있음)이면 null이고, 주소는 getSourceUrl()이 만든다
     */
    @Column(name = "source_url", columnDefinition = "text")
    private String sourceUrl;

    /** source_subforum_name 칼럼 길이. 앞뒤 공백을 지운 뒤의 길이를 이 값으로 확인한다 */
    public static final int MAX_SOURCE_SUBFORUM_NAME_LENGTH = 100;

    /**
     * 출처 게시판 이름. 문서를 만든 뒤 게시판 페이지 제목에서 채운다(MemeSourceSubforumServiceImpl).
     * 커뮤니티 글이 아니거나 게시판을 모르거나 못 구하면 null. 게시판 목록 주소는 저장하지 않고 만든다(getSourceSubforumUrl)
     */
    @Column(name = "source_subforum_name", length = MAX_SOURCE_SUBFORUM_NAME_LENGTH)
    private String sourceSubforumName;

    /** 출처의 제목 */
    private String title;

    /**
     * 저장한 썸네일 이미지 파일명 (예: 3f2c...e1.jpg). 주소가 아니라 파일명이고, 화면은 GET /api/lookup/memes/thumbnails/{파일명}으로 불러온다.
     * 문서를 만든 뒤 출처에서 이미지를 받아 저장하면 채운다(MemeThumbnailServiceImpl). 못 받았으면 null이고 화면에서 대체 이미지를 보여 준다.
     */
    @Column(length = 500)
    private String thumbnail;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private MemeStatus status;

    /**
     * 만든 사람이 지운 시각. 지우지 않았으면 null(논리 삭제). 지운 문서는 숨김 상태이기도 해서 공개 조회에서 저절로 빠진다.
     * 같은 단어·출처로 다시 쓰면 되살린다(MemeRepository.revive)
     */
    private LocalDateTime deletedAt;

    /** 문서를 처음 만든 회원 id (users.id) */
    @Column(nullable = false)
    private Long userId;

    private Meme(String word, Long userId, String title) {
        this.word = word;
        this.userId = userId;
        this.title = title;
        this.status = MemeStatus.PUBLIC;
    }

    /**
     * 단어는 normalizeWord로 바꿔 저장한다. 출처 주소는 필수이고 제목은 없으면 null.
     * 출처가 커뮤니티 글(SourcePost.parse)이면 세 칼럼에, 아니면 SourceUrl.normalize로 바꿔 source_url에 저장한다.
     * 썸네일은 비워 두고, 문서가 저장된 뒤 출처에서 이미지를 받아 changeThumbnail로 채운다.
     */
    public static Meme create(String word, Long userId, String sourceUrl, String title) {
        Objects.requireNonNull(sourceUrl, "출처 주소는 필수입니다");
        Meme meme = new Meme(normalizeWord(word), userId, title);
        Optional<SourcePost> post = SourcePost.parse(sourceUrl);
        if (post.isPresent()) {
            meme.sourceSite = post.get().site();
            meme.sourceSubforum = post.get().subforum();
            meme.sourcePostId = post.get().postId();
        } else {
            meme.sourceUrl = SourceUrl.normalize(sourceUrl);
        }
        return meme;
    }

    /** 출처 글 (사이트, 게시판, 글 id). 커뮤니티 글이 아니면 empty */
    public Optional<SourcePost> getSourcePost() {
        return sourceSite == null ? Optional.empty()
                : Optional.of(new SourcePost(sourceSite, sourceSubforum, sourcePostId));
    }

    /** PC에서 열 출처 주소. 커뮤니티 글은 세 칼럼으로 만들고, 아니면 저장한 주소 */
    public String getSourceUrl() {
        return getSourcePost().map(SourcePost::desktopUrl).orElse(sourceUrl);
    }

    /** 모바일에서 열 출처 주소. 커뮤니티 글이 아니면 getSourceUrl()과 같다 */
    public String getSourceMobileUrl() {
        return getSourcePost().map(SourcePost::mobileUrl).orElse(sourceUrl);
    }

    /** 출처 게시판 목록 주소. 게시판 이름이 있을 때만 준다(이름과 주소는 둘 다 있거나 둘 다 null) */
    public String getSourceSubforumUrl() {
        return sourceSubforumName == null ? null
                : getSourcePost().flatMap(SourcePost::boardUrl).orElse(null);
    }

    /** 저장한 썸네일 이미지 파일명을 기록한다 */
    public void changeThumbnail(String filename) {
        this.thumbnail = Objects.requireNonNull(filename, "filename");
    }

    /**
     * 출처 게시판 이름을 기록한다. 게시판을 아는 커뮤니티 글이어야 하고, 이름은 앞뒤 공백(NBSP 포함)을 지운 뒤
     * 보이는 글자가 있고 100자 이하여야 한다. 아니면 바꾸지 않는다.
     * 외부 페이지 제목에서 온 값이라 제어 문자(&amp;#0; 등을 푼 NULL 문자)가 있으면 받지 않는다. PostgreSQL은 NULL 문자를 저장하지 못한다.
     */
    public void changeSourceSubforum(String name) {
        if (name == null || sourceSubforum == null) {
            return;
        }
        String stripped = stripEdges(name);
        if (!stripped.matches(TextPattern.HAS_VISIBLE)
                || !stripped.matches(TextPattern.NO_CONTROL)
                || stripped.length() > MAX_SOURCE_SUBFORUM_NAME_LENGTH) {
            return;
        }
        this.sourceSubforumName = stripped;
    }

    /**
     * 게시판을 모르던 출처 글(네이트판·블라인드, 무코 짧은 주소)의 게시판 id와 이름을 함께 기록한다. 글 페이지에서 읽은 값이다.
     * 글 id만으로 같은 글을 찾는 사이트(postIdPerSubforum이 false)이고 게시판을 아직 모를 때만 바꾼다.
     * 같은 글 찾기(findSamePost)는 이 사이트의 게시판을 보지 않아서, 채워도 중복 확인에는 영향이 없다.
     * id와 이름 중 하나라도 받을 수 없는 값(빈 값, 제어 문자, /, 100자 넘음)이면 둘 다 바꾸지 않는다
     */
    public void fillSourceSubforum(String subforum, String name) {
        if (subforum == null || name == null || sourceSite == null || sourceSite.isPostIdPerSubforum()
                || sourceSubforum != null) {
            return;
        }
        String id = stripEdges(subforum);
        if (!id.matches(TextPattern.HAS_VISIBLE) || !id.matches(TextPattern.NO_CONTROL) || id.contains("/")
                || id.length() > MAX_SOURCE_ID_LENGTH) {
            return;
        }
        this.sourceSubforum = id;
        changeSourceSubforum(name);
        if (sourceSubforumName == null) {
            this.sourceSubforum = null;
        }
    }

    /** 앞뒤의 공백·NBSP 등 유니코드 공백을 지운다. strip()은 NBSP(U+00A0)를 지우지 않는다 */
    private static String stripEdges(String value) {
        int start = 0;
        int end = value.length();
        while (start < end && isEdgeSpace(value.charAt(start))) {
            start++;
        }
        while (end > start && isEdgeSpace(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(start, end);
    }

    private static boolean isEdgeSpace(char ch) {
        return Character.isWhitespace(ch) || Character.isSpaceChar(ch);
    }

    /** 저장한 썸네일 파일명을 비운다. 파일은 호출하는 쪽이 커밋된 뒤에 지운다 */
    public void clearThumbnail() {
        this.thumbnail = null;
    }

    /**
     * 출처 제목. 앞뒤 공백은 지우고, 눈에 보이는 글자가 없으면(공백·NBSP·폭 없는 공백 등만) null(제목 없음).
     * 길이와 제어 문자는 요청에서 막는다(등록 때와 같이 최대 255자).
     */
    public void changeTitle(String title) {
        this.title = title == null || !title.matches(TextPattern.HAS_VISIBLE) ? null : title.strip();
    }

    /**
     * 단어 저장·조회·검색에 공통으로 쓰는 형태. 눈으로 같아 보이는 단어가 다른 문서가 되지 않게 맞춘다.
     * 1. 유니코드 NFKC 정규화: 자모가 분리된 한글(NFD)을 합치고, 전각 문자(ＴＭＩ)를 일반 문자로 바꾼다
     *    (①→1, x²→x2처럼 모양을 단순하게 바꾸는 것도 포함된다)
     * 2. 보이지 않는 문자(INVISIBLE)를 지운다. 단어 중간의 일반 공백은 남긴다
     * 3. 앞뒤 공백을 지우고 소문자로 바꾼다
     * 보이지 않는 문자만 있던 단어는 빈 문자열이 된다. 저장 전에 서비스에서 MEME_WORD_BLANK로 막는다.
     * - 대소문자: 소문자로 저장해서 TMI와 tmi는 같은 단어다.
     * - 띄어쓰기: 다른 단어로 본다("알잘딱 깔센"과 "알잘딱깔센"은 다른 문서).
     * Locale.ROOT: 실행 환경 언어 설정(예: 터키어)에 따라 i·I 변환이 달라지지 않게 한다.
     * 소문자로 바꾸면 길어지는 글자가 있다(예: "İ" → "i̇" 2글자). 저장 전에는 바꾼 뒤의 길이를 MAX_WORD_LENGTH로 확인한다.
     */
    public static String normalizeWord(String word) {
        return stripInvisible(word).toLowerCase(Locale.ROOT);
    }

    /**
     * normalizeWord에서 소문자로 바꾸기만 뺀 것. 대소문자를 구분하는 주소 조각(보배드림 No=, 블라인드 글 id)을
     * 검색어에서 읽을 때 쓴다. 복사할 때 딸려 온 보이지 않는 문자는 지운다
     */
    public static String stripInvisible(String text) {
        String composed = Normalizer.normalize(text, Normalizer.Form.NFKC);
        return INVISIBLE.matcher(composed).replaceAll("").strip();
    }

    /** 검색·목록에 보이는 상태. 경고 문서도 공개 문서처럼 보인다. 상태가 늘어도 저절로 보이지 않게 직접 나열한다 */
    public static final List<MemeStatus> VISIBLE_STATUSES = List.of(MemeStatus.PUBLIC, MemeStatus.WARNED);

    /** 관리자 숨김. 출처 자체가 유해할 때(선정적, 불법 등) 그 문서만 숨긴다 */
    public void hide() {
        this.status = MemeStatus.HIDDEN;
    }

    /**
     * 숨김 해제. 같은 단어에 경고가 걸려 있으면(wordWarned) 경고 상태로, 아니면 공개로 돌린다.
     * 숨김이 아니면 아무것도 바꾸지 않는다
     */
    public void show(boolean wordWarned) {
        if (isHidden()) {
            this.status = wordWarned ? MemeStatus.WARNED : MemeStatus.PUBLIC;
        }
    }

    /** 단어 경고. 공개 문서만 경고 상태가 되고, 숨긴 문서는 그대로 둔다 */
    public void warn() {
        if (status == MemeStatus.PUBLIC) {
            this.status = MemeStatus.WARNED;
        }
    }

    /** 단어 경고 해제. 경고 문서만 공개로 돌리고, 숨긴 문서는 그대로 둔다 */
    public void unwarn() {
        if (status == MemeStatus.WARNED) {
            this.status = MemeStatus.PUBLIC;
        }
    }

    /** 만든 사람이 지운다. 썸네일 파일은 실제로 지우므로 파일명도 비운다(MemeThumbnailServiceImpl) */
    public void markDeleted(LocalDateTime now) {
        this.deletedAt = Objects.requireNonNull(now, "now");
        this.status = MemeStatus.HIDDEN;
        this.thumbnail = null;
    }

    public boolean isDeleted() {
        return deletedAt != null;
    }

    public boolean isHidden() {
        return status == MemeStatus.HIDDEN;
    }

    public boolean isWarned() {
        return status == MemeStatus.WARNED;
    }
}
