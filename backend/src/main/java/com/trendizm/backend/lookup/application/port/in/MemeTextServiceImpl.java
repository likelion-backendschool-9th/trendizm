package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.lookup.application.port.MemeTextService;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemeTextServiceImpl implements MemeTextService {

    private final MemeRepository memeRepository;
    private final MemeInterpretationRepository interpretationRepository;

    /** 임베딩(MemeEmbeddingServiceImpl.embeddingText)과 같은 글을 만든다. 글이 같으면 AI를 다시 부르지 않게 쓰는 쪽이 해시로 비교한다 */
    @Override
    public Optional<String> getText(Long memeId) {
        return memeRepository.findById(memeId)
                .filter(meme -> !meme.isHidden() && !meme.isDeleted())
                .map(meme -> MemeEmbeddingServiceImpl.embeddingText(meme, interpretationRepository
                        .findTopByMemeIdOrderByTrust(memeId, PageRequest.of(0, MemeEmbeddingServiceImpl.TOP_OPINIONS))));
    }

    @Override
    public List<Long> getVisibleMemeIds(Long afterId, int limit) {
        return memeRepository.findByIdGreaterThanAndStatusInOrderByIdAsc(afterId == null ? 0L : afterId,
                        Meme.VISIBLE_STATUSES, PageRequest.of(0, Math.max(1, limit)))
                .stream()
                .filter(meme -> !meme.isDeleted())
                .map(Meme::getId)
                .toList();
    }
}
