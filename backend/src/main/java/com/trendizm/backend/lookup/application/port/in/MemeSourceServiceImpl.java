package com.trendizm.backend.lookup.application.port.in;

import com.trendizm.backend.lookup.application.dto.MemeSourceLinkResponse;
import com.trendizm.backend.lookup.application.dto.MemeSourceResponse;
import com.trendizm.backend.lookup.application.port.MemeEmbeddingService;
import com.trendizm.backend.lookup.application.port.MemeSourceService;
import com.trendizm.backend.lookup.application.port.out.MemeInterpretationRepository;
import com.trendizm.backend.lookup.application.port.out.MemeRepository;
import com.trendizm.backend.lookup.domain.entity.Meme;
import com.trendizm.backend.lookup.domain.entity.MemeInterpretation;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemeSourceServiceImpl implements MemeSourceService {

    /** 문서마다 근거로 줄 의견 수. 임베딩 글에 넣는 의견 수와 같다 */
    private static final int TOP_OPINIONS = MemeEmbeddingServiceImpl.TOP_OPINIONS;

    private final MemeRepository memeRepository;
    private final MemeInterpretationRepository interpretationRepository;
    private final MemeEmbeddingService embeddingService;

    /** 의견은 문서마다 한 번씩 조회한다. 문서는 검색 개수(기본 5)만큼이라 많지 않다 */
    @Override
    public List<MemeSourceResponse> getSources(List<Long> memeIds) {
        if (memeIds.isEmpty()) {
            return List.of();
        }
        Map<Long, Meme> visible = memeRepository.findByIdIn(memeIds).stream()
                .filter(meme -> !meme.isHidden())
                .collect(Collectors.toMap(Meme::getId, Function.identity()));
        List<MemeSourceResponse> sources = new ArrayList<>();
        for (Long memeId : memeIds) {
            Meme meme = visible.get(memeId);
            if (meme == null) {
                embeddingService.refreshLater(memeId);
                continue;
            }
            List<MemeSourceResponse.Opinion> opinions = interpretationRepository
                    .findTopByMemeIdOrderByTrust(memeId, PageRequest.of(0, TOP_OPINIONS)).stream()
                    .map(MemeSourceServiceImpl::toOpinion)
                    .toList();
            sources.add(new MemeSourceResponse(meme.getId(), meme.getWord(), meme.getTitle(), meme.getSourceUrl(),
                    meme.isWarned(), opinions));
        }
        return sources;
    }

    private static MemeSourceResponse.Opinion toOpinion(MemeInterpretation interpretation) {
        return new MemeSourceResponse.Opinion(interpretation.getMeaning(), interpretation.getContent(),
                interpretation.getAgreeCount(), interpretation.getDisagreeCount());
    }

    @Override
    public List<MemeSourceLinkResponse> getLinks(Collection<Long> memeIds) {
        if (memeIds.isEmpty()) {
            return List.of();
        }
        return memeRepository.findByIdIn(memeIds).stream()
                .filter(meme -> !meme.isHidden())
                .map(MemeSourceLinkResponse::from)
                .toList();
    }
}
