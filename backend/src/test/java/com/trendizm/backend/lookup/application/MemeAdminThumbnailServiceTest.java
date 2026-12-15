package com.trendizm.backend.lookup.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.lookup.application.dto.MemeThumbnailRefreshResponse;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeAdminService;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.application.port.out.external.DownloadedImage;
import com.trendizm.backend.lookup.application.port.out.external.ThumbnailStorage;
import com.trendizm.backend.lookup.application.port.out.external.WebImageClient;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.enums.MemeStatus;
import com.trendizm.backend.lookup.domain.enums.ThumbnailImageType;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * 관리자 썸네일 지우기·다시 받기. 외부 접속과 파일 저장은 mock이다.
 * 파일 삭제는 커밋 뒤에 일어나므로 테스트 트랜잭션으로 감싸 롤백하지 않는다.
 */
@SpringBootTest
@Sql(statements = {"DELETE FROM meme_interpretations", "DELETE FROM memes", "DELETE FROM users"},
        executionPhase = Sql.ExecutionPhase.AFTER_TEST_METHOD)
class MemeAdminThumbnailServiceTest {

    private static final byte[] JPG = {(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
    private static final String OLD = "0123456789abcdef0123456789abcdef.jpg";
    private static final String NEW = "fedcba9876543210fedcba9876543210.png";
    private static final String YOUTUBE = "https://youtu.be/abc123";
    private static final String YOUTUBE_IMAGE = "https://i.ytimg.com/vi/abc123/hqdefault.jpg";

    @Autowired private MemeAdminService memeAdminService;
    @Autowired private MemeRepository memeRepository;
    @Autowired private TransactionTemplate transactionTemplate;
    @Autowired private PlatformTransactionManager transactionManager;

    @MockitoBean private WebImageClient webImageClient;
    @MockitoBean private ThumbnailStorage thumbnailStorage;

    /** 파일을 지우는 시점에는 다른 트랜잭션에서도 커밋된 썸네일 파일명이 보여야 한다 */
    private void deleteSeesCommittedThumbnail(String filename, Long memeId, String expectedThumbnail) {
        doAnswer(invocation -> {
            TransactionTemplate requiresNew = new TransactionTemplate(transactionManager);
            requiresNew.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
            String thumbnail = requiresNew.execute(status -> memeRepository.findById(memeId).orElseThrow().getThumbnail());
            assertThat(thumbnail).isEqualTo(expectedThumbnail);
            return null;
        }).when(thumbnailStorage).delete(filename);
    }

    private Long save(String word, String sourceUrl, String thumbnail, boolean hidden) {
        Meme meme = Meme.create(word, 1L, sourceUrl, "옛 제목");
        if (hidden) {
            meme.hide();
        }
        if (thumbnail != null) {
            meme.changeThumbnail(thumbnail);
        }
        return memeRepository.save(meme).getId();
    }

    private Meme meme(Long id) {
        return memeRepository.findById(id).orElseThrow();
    }

    @Test
    @DisplayName("썸네일 지우기: 파일을 커밋 뒤에 지우고 DB는 null. 이미 없으면 파일을 지우지 않는다. 숨긴 문서도 된다")
    void 썸네일_지우기() {
        Long hidden = save("숨김밈", YOUTUBE, OLD, true);
        Long empty = save("없는밈", "https://example.com/empty", null, false);
        deleteSeesCommittedThumbnail(OLD, hidden, null);
        String word = meme(hidden).getWord();
        String sourceUrl = meme(hidden).getSourceUrl();

        assertThat(memeAdminService.removeThumbnail(hidden).status()).isEqualTo("hidden");
        assertThat(memeAdminService.removeThumbnail(empty).title()).isEqualTo("옛 제목");

        assertThat(meme(hidden).getThumbnail()).isNull();
        assertThat(meme(hidden).getWord()).isEqualTo(word);
        assertThat(meme(hidden).getSourceUrl()).isEqualTo(sourceUrl);
        assertThat(meme(hidden).getStatus()).isEqualTo(MemeStatus.HIDDEN);
        assertThat(meme(empty).getThumbnail()).isNull();
        verify(thumbnailStorage).delete(OLD);
    }

    @Test
    @DisplayName("지운 문서와 없는 문서의 썸네일 지우기·다시 받기는 MEME_NOT_FOUND이고 외부에 접속하지 않는다")
    void 썸네일_없는_문서() {
        Long deleted = save("지운밈", "https://example.com/deleted", OLD, false);
        transactionTemplate.executeWithoutResult(status -> meme(deleted).markDeleted(LocalDateTime.now()));

        assertThatThrownBy(() -> memeAdminService.removeThumbnail(deleted))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
        assertThatThrownBy(() -> memeAdminService.refreshThumbnail(deleted))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
        assertThatThrownBy(() -> memeAdminService.removeThumbnail(-1L))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);
        verifyNoInteractions(webImageClient);
        verify(thumbnailStorage, never()).delete(any());
    }

    @Test
    @DisplayName("다시 받기: 유튜브는 페이지에 접속하지 않고 새 파일로 바꾼 뒤 예전 파일을 커밋 뒤에 지운다")
    void 다시_받기_성공() {
        Long id = save("유튜브밈", YOUTUBE, OLD, true);
        deleteSeesCommittedThumbnail(OLD, id, NEW);
        given(webImageClient.download(YOUTUBE_IMAGE))
                .willReturn(Optional.of(new DownloadedImage(JPG, ThumbnailImageType.JPG)));
        given(thumbnailStorage.save(JPG, ThumbnailImageType.JPG)).willReturn(NEW);

        MemeThumbnailRefreshResponse result = memeAdminService.refreshThumbnail(id);

        assertThat(result.found()).isTrue();
        assertThat(result.meme().word()).isEqualTo(meme(id).getWord());
        assertThat(result.meme().sourceUrl()).isEqualTo(meme(id).getSourceUrl());
        assertThat(result.meme().title()).isEqualTo("옛 제목");
        assertThat(result.meme().status()).isEqualTo("hidden");
        assertThat(meme(id).getThumbnail()).isEqualTo(NEW);
        verify(webImageClient, never()).findImageUrl(any());
        verify(thumbnailStorage).delete(OLD);
        verify(thumbnailStorage, never()).delete(NEW);
    }

    @Test
    @DisplayName("다시 받기: 이미지를 못 받으면 found는 false이고 예전 썸네일을 유지한다")
    void 다시_받기_실패() {
        Long youtube = save("실패밈", YOUTUBE, OLD, false);
        Long page = save("페이지밈", "https://example.com/page", OLD, false);
        given(webImageClient.download(YOUTUBE_IMAGE)).willReturn(Optional.empty());
        given(webImageClient.findImageUrl("https://example.com/page")).willReturn(Optional.empty());

        assertThat(memeAdminService.refreshThumbnail(youtube).found()).isFalse();
        assertThat(memeAdminService.refreshThumbnail(page).found()).isFalse();

        assertThat(meme(youtube).getThumbnail()).isEqualTo(OLD);
        assertThat(meme(page).getThumbnail()).isEqualTo(OLD);
        verify(thumbnailStorage, never()).save(any(), any());
        verify(thumbnailStorage, never()).delete(any());
    }

    @Test
    @DisplayName("다시 받는 사이 문서가 지워지면 새 파일을 지우고 MEME_NOT_FOUND")
    void 받는_사이_삭제() {
        Long id = save("사라짐", YOUTUBE, OLD, false);
        given(webImageClient.download(YOUTUBE_IMAGE)).willAnswer(invocation -> {
            transactionTemplate.executeWithoutResult(status -> meme(id).markDeleted(LocalDateTime.now()));
            return Optional.of(new DownloadedImage(JPG, ThumbnailImageType.JPG));
        });
        given(thumbnailStorage.save(JPG, ThumbnailImageType.JPG)).willReturn(NEW);

        assertThatThrownBy(() -> memeAdminService.refreshThumbnail(id))
                .isInstanceOf(BusinessException.class)
                .extracting(e -> ((BusinessException) e).getErrorCode())
                .isEqualTo(MemeErrorCode.MEME_NOT_FOUND);

        assertThat(meme(id).isDeleted()).isTrue();
        assertThat(meme(id).getThumbnail()).isNull();
        verify(thumbnailStorage).delete(NEW);
        verify(thumbnailStorage, never()).delete(OLD);
    }
}
