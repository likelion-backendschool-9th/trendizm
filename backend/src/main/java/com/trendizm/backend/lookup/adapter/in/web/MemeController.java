package com.trendizm.backend.lookup.adapter.in.web;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.web.ClientIp;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.lookup.application.dto.command.MemeListQuery;
import com.trendizm.backend.lookup.application.dto.LookupMemeResponse;
import com.trendizm.backend.lookup.application.dto.LookupMemesResponse;
import com.trendizm.backend.lookup.application.exception.MemeErrorCode;
import com.trendizm.backend.lookup.application.port.MemeService;
import com.trendizm.backend.lookup.application.port.MemeSite;
import com.trendizm.backend.lookup.application.port.MemeSort;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

/**
 * 밈 문서 조회. 조회(GET)는 로그인 없이 허용한다 (auth/adapter/out/security/SecurityConfig).
 * 단어는 경로가 아니라 쿼리 파라미터로 받는다. 단어에 '/'나 '%'가 들어가면 경로에서는 Spring Security가 400으로 막는다.
 * 같은 단어라도 출처가 다르면 다른 문서라서, q로 찾으면 출처별 문서 목록을 주고 화면에서 골라 /memes/{memeId}로 들어간다.
 * 문서는 첫 의견을 쓸 때 함께 만들어지므로 등록 API는 따로 두지 않는다. 숨김은 관리자 API(12.x)에서 한다.
 */
@RestController
@RequestMapping("/api/lookup/memes")
@RequiredArgsConstructor
public class MemeController {

    /** 비로그인 요청이면 principal이 문자열 "anonymousUser"라서 null로 바꾼다 */
    private static final String OPTIONAL_USER_ID = "#this == 'anonymousUser' ? null : id";

    private final MemeService memeService;

    /**
     * 공개 의견이 있는 문서 목록. keyword를 주면 단어에 keyword가 들어간 문서만. q가 있으면 getMemesByWord가 처리한다.
     * site는 all(기본)·youtube·instagram·tiktok·threads·x·other(나머지), 없는 값이면 MEME_INVALID_SITE.
     * sort는 latest(기본, 최근 등록순)·opinions(의견 많은 순), 없는 값이면 MEME_INVALID_SORT
     */
    @GetMapping(params = "!q")
    public PageResponse<LookupMemesResponse> getMemes(
            @RequestParam(required = false)
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "검색어에 쓸 수 없는 문자가 들어 있습니다.") String keyword,
            @RequestParam(defaultValue = "all") String site,
            @RequestParam(defaultValue = "latest") String sort,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size) {
        MemeSite parsedSite = MemeSite.fromSlug(site.strip())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INVALID_SITE));
        MemeSort parsedSort = MemeSort.fromSlug(sort.strip())
                .orElseThrow(() -> new BusinessException(MemeErrorCode.MEME_INVALID_SORT));
        return memeService.getMemes(new MemeListQuery(keyword, parsedSite, parsedSort, page, size));
    }

    /**
     * 단어가 정확히 같은 문서 목록(출처별, 의견 많은 순). 예: GET /api/lookup/memes?q=알잘딱깔센
     * sourceUrl을 주면 그 출처의 문서만(0개 또는 1개). 예: ?q=알잘딱깔센&amp;sourceUrl=https%3A%2F%2Fyoutu.be%2Fabc
     * 값은 URL 인코딩해서 보낸다. 출처 주소의 ?·&amp;를 인코딩하지 않으면 다른 파라미터로 잘린다.
     * from=search는 검색창에서 입력한 검색이라는 표시다. 그때만(출처 주소 없이 찾고, 결과가 1건 이상일 때) 인기 검색어에 센다(#194).
     * 결과가 없는 검색어는 세지 않는다. 아무 말이나 검색해 집계 키를 늘리지 못하게 하기 위해서다.
     * 비로그인 방문자는 사용자 IP(X-Real-IP, global.web.ClientIp)로 구별해 같은 사람의 검색을 한 번만 센다
     */
    @GetMapping(params = "q")
    public PageResponse<LookupMemesResponse.Search> getMemesByWord(
            @RequestParam
            @NotBlank(message = "단어를 입력해 주세요.")
            @Size(max = 100, message = "단어는 100자 이하여야 합니다.")
            @Pattern(regexp = TextPattern.NO_CONTROL, message = "단어에 쓸 수 없는 문자가 들어 있습니다.") String q,
            @RequestParam(required = false)
            @Size(max = 2000, message = "출처 주소는 2000자 이하여야 합니다.")
            @Pattern(regexp = WebUrlPattern.OPTIONAL, message = "출처 주소는 http:// 또는 https://로 시작하는 올바른 주소여야 합니다.")
            String sourceUrl,
            @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId,
            @RequestParam(defaultValue = "0")
            @Min(value = 0, message = "page는 0 이상이어야 합니다.")
            @Max(value = 1_000_000, message = "page는 1000000 이하여야 합니다.") int page,
            @RequestParam(defaultValue = "20")
            @Min(value = 1, message = "size는 1 이상이어야 합니다.")
            @Max(value = 100, message = "size는 100 이하여야 합니다.") int size,
            @RequestParam(required = false) String from,
            @RequestHeader(value = ClientIp.HEADER, required = false) String clientIp) {
        PageResponse<LookupMemesResponse.Search> memes = memeService.getMemesByWord(q, sourceUrl, viewerId, page, size);
        if ("search".equals(from) && (sourceUrl == null || sourceUrl.isBlank()) && page == 0 && !memes.content().isEmpty()) {
            memeService.recordSearch(q, viewerId, clientIp);
        }
        return memes;
    }

    /** 문서 하나. 목록에서 고른 문서를 조회한다 */
    @GetMapping("/{memeId}")
    public LookupMemeResponse getMeme(
            @PathVariable Long memeId,
            @AuthenticationPrincipal(expression = OPTIONAL_USER_ID) Long viewerId) {
        return memeService.getMeme(memeId, viewerId);
    }
}
