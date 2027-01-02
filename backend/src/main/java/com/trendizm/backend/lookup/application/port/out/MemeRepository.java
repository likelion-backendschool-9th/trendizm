package com.trendizm.backend.lookup.application.port.out;

import com.trendizm.backend.lookup.application.port.out.external.MemeStatusCount;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.lookup.domain.enums.SourceSite;
import com.trendizm.backend.lookup.domain.vo.SourcePost;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * 구현체는 adapter/out/persistence/JpaMemeRepository (Spring Data가 자동 구현).
 * 메서드 이름을 Spring Data 규칙(findByXxx 등)대로 추가하면 쿼리를 따로 쓰지 않아도 된다.
 */
public interface MemeRepository {

    Meme save(Meme meme);

    /** 바로 DB에 반영한다 */
    Meme saveAndFlush(Meme meme);

    Optional<Meme> findById(Long id);

    /**
     * 문서를 행 잠금(SELECT ... FOR UPDATE)으로 읽는다. 의견 쓰기와 문서 삭제가 겹쳐,
     * 지운 문서에 새 의견이 달려 아무에게도 보이지 않게 되는 것을 막는다
     */
    Optional<Meme> findByIdForUpdate(Long id);

    /** findByWordAndSourceUrl을 행 잠금으로. 의견을 쓸 때 쓴다(이유는 findByIdForUpdate와 같다) */
    Optional<Meme> findByWordAndSourceUrlForUpdate(String word, String sourceUrl);

    /**
     * 단어와 출처 글이 같은 문서들(상태 무관, id 순). 글 id가 게시판마다 따로가 아닌 사이트(anySubforum)는 게시판을 보지 않는다.
     * DB 제약이 없어서 예전 데이터에는 여러 개일 수 있다. 직접 부르지 않고 findSamePost를 쓴다
     */
    List<Meme> findByWordAndSourcePost(String word, SourceSite site, String subforum, String postId, boolean anySubforum);

    /** findByWordAndSourcePost를 행 잠금으로. 직접 부르지 않고 findSamePostForUpdate를 쓴다 */
    List<Meme> findByWordAndSourcePostForUpdate(String word, SourceSite site, String subforum, String postId, boolean anySubforum);

    /** 단어와 출처 글이 같은 문서(상태 무관). 여러 개면 먼저 만든 것. word는 Meme.normalizeWord로 바꿔서 넘긴다 */
    default Optional<Meme> findSamePost(String word, SourcePost post) {
        return findByWordAndSourcePost(word, post.site(), post.subforum(), post.postId(),
                !post.site().isPostIdPerSubforum()).stream().findFirst();
    }

    /** findSamePost를 행 잠금으로. 의견을 쓸 때 쓴다 */
    default Optional<Meme> findSamePostForUpdate(String word, SourcePost post) {
        return findByWordAndSourcePostForUpdate(word, post.site(), post.subforum(), post.postId(),
                !post.site().isPostIdPerSubforum()).stream().findFirst();
    }

    /**
     * 지운 문서를 새로 만든 문서처럼 되살린다. 같은 단어·출처의 문서를 하나로 두려고 새 행을 넣지 않는다.
     * created_at은 엔티티로 바꿀 수 없어서 쿼리로 바꾼다. 지운 문서가 아니면 0
     */
    int revive(Long id, Long userId, String title, MemeStatus status, LocalDateTime now);

    /**
     * 상태와 관계없이 찾는다. 문서를 만들기 전 중복 확인용(숨김 문서도 같은 문서로 본다).
     * DB 제약이 없어서 여러 개일 수 있고, 그때는 먼저 만든 문서를 준다. word는 Meme.normalizeWord, sourceUrl은 SourceUrl.normalize로 바꿔서 넘긴다
     */
    Optional<Meme> findByWordAndSourceUrl(String word, String sourceUrl);

    /**
     * 단어가 같은 문서들(출처별)을 공개 의견이 많은 순(같으면 최근 등록순)으로. pageable의 정렬은 쓰지 않는다.
     * word는 Meme.normalizeWord로 바꿔서 넘긴다. 보여 줄 상태는 Meme.VISIBLE_STATUSES
     */
    Page<Meme> findByWordOrderByOpinionCount(String word, Collection<MemeStatus> statuses, Pageable pageable);

    /** 만든 사람이 지운 문서는 뺀다(숨김 상태이기도 해서 따로 거른다). 관리자 목록에 쓴다 */
    Page<Meme> findByStatusInAndDeletedAtIsNull(Collection<MemeStatus> statuses, Pageable pageable);

    /**
     * 공개 의견이 있는 문서를 최근 등록순으로. pageable의 정렬은 쓰지 않는다.
     *
     * @param keyword 단어에 들어간 글자. Meme.normalizeWord로 바꿔서 넘긴다. 빈 문자열이면 거르지 않는다
     * @param onlyUrl 출처 주소가 이 정규식에 맞는 문서만(대소문자 무시). 빈 문자열이면 거르지 않는다
     * @param exceptUrl 출처 주소가 이 정규식에 맞지 않는 문서만(대소문자 무시). 빈 문자열이면 거르지 않는다.
     *                  커뮤니티 글(source_url 없음)은 맞지 않는 쪽으로 본다(onlyUrl에는 들지 않는다)
     */
    Page<Meme> findWithOpinionsOrderByLatest(Collection<MemeStatus> statuses, String keyword, String onlyUrl, String exceptUrl, Pageable pageable);

    /** findWithOpinionsOrderByLatest와 같은 조건으로, 공개 의견이 많은 순(같으면 최근 등록순) */
    Page<Meme> findWithOpinionsOrderByOpinionCount(Collection<MemeStatus> statuses, String keyword, String onlyUrl, String exceptUrl, Pageable pageable);

    /** 출처 글이 같은 문서(관리자 검색에 글 주소를 넣었을 때). 만든 사람이 지운 문서는 뺀다. 게시판은 findByWordAndSourcePost와 같이 본다 */
    Page<Meme> findAdminBySourcePost(Collection<MemeStatus> statuses, SourceSite site, String subforum, String postId,
                                     boolean anySubforum, Pageable pageable);

    /**
     * 단어에 word가, 또는 출처 주소에 sourceUrl이 들어간 문서(관리자 검색). 두 statuses에는 같은 값을 넘긴다.
     * 커뮤니티 글은 source_url이 없어서 주소로는 찾지 않는다(findAdminBySourcePost).
     * word는 Meme.normalizeWord, sourceUrl은 SourceUrl.normalize로 바꿔서 넘긴다(%, _는 Spring Data가 이스케이프한다)
     */
    Page<Meme> findByStatusInAndDeletedAtIsNullAndWordContainingOrStatusInAndDeletedAtIsNullAndSourceUrlContainingIgnoreCase(
            Collection<MemeStatus> wordStatuses, String word,
            Collection<MemeStatus> sourceUrlStatuses, String sourceUrl, Pageable pageable);

    /** 상태별 문서 수를 한 번에. 만든 사람이 지운 문서는 세지 않는다. 문서가 없는 상태는 결과에 없다. 따로 세면 그 사이 숨김이 바뀌어 합이 틀어질 수 있다 */
    List<MemeStatusCount> countGroupByStatus();

    /** 단어의 모든 문서(상태 무관). 관리자 단어 경고 걸기·풀기용. word는 Meme.normalizeWord로 바꿔서 넘긴다 */
    List<Meme> findByWord(String word);

    /** id가 afterId보다 큰 문서를 id 순으로(관리자 임베딩 채우기에서 나눠 처리할 때). pageable의 정렬은 쓰지 않는다 */
    List<Meme> findByIdGreaterThanAndStatusInOrderByIdAsc(Long afterId, Collection<MemeStatus> statuses, Pageable pageable);

    /** 단어에 이 상태의 문서가 있는지. 새 문서·숨김 해제 때 단어 경고를 이어받을지 확인한다 */
    boolean existsByWordAndStatus(String word, MemeStatus status);

    /** 여러 개를 한 번에(상태 무관). 관리자 신고 목록에서 대상 정보를 붙일 때 쓴다 */
    List<Meme> findByIdIn(Collection<Long> ids);

    /** words 중 statuses 상태이고 지우지 않은 문서가 있는 단어(인기 검색어에 보일 검색어 고르기) */
    List<String> findWordsWithMemes(Collection<String> words, Collection<MemeStatus> statuses);
}
