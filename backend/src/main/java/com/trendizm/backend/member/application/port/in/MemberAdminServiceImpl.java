package com.trendizm.backend.member.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.member.application.dto.MemberAdminStats;
import com.trendizm.backend.member.application.dto.MemberAdminSummary;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberAdminService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.application.port.out.MemberStatusCount;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.enums.MemberStatus;
import java.text.Normalizer;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberAdminServiceImpl implements MemberAdminService {

    private static final Sort LATEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");

    /** 닉네임·이메일에는 들어갈 수 없는 문자(NicknamePattern과 같다). 복사할 때 딸려 온 보이지 않는 문자를 지운다 */
    private static final Pattern NOT_ALLOWED =
            Pattern.compile("[\\s\\p{Z}\\p{Cc}\\p{Cf}\\u115F\\u1160\\u3164\\uFFA0\\u2800]");

    private final MemberRepository memberRepository;

    @Override
    public PageResponse<MemberAdminSummary> getMembers(String status, String keyword, int page, int size) {
        return PageResponse.from(
                memberRepository.searchActiveAccounts(parseStatuses(status), normalizeKeyword(keyword),
                        PageRequest.of(page, size, LATEST_FIRST)),
                MemberAdminSummary::from);
    }

    @Override
    public MemberAdminStats getStats() {
        Map<MemberStatus, Long> counts = memberRepository.countGroupByStatus().stream()
                .collect(Collectors.toMap(MemberStatusCount::status, MemberStatusCount::count));
        long active = counts.getOrDefault(MemberStatus.ACTIVE, 0L);
        long suspended = counts.getOrDefault(MemberStatus.SUSPENDED, 0L);
        return new MemberAdminStats(active + suspended, active, suspended);
    }

    /** 변경 감지로 저장한다(status 칼럼만) */
    @Override
    @Transactional
    public void changeSuspension(Long memberId, boolean suspended) {
        Member member = memberRepository.findById(memberId)
                .filter(found -> !found.isWithdrawn())
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
        if (!suspended) {
            member.unsuspend();
            return;
        }
        if (member.isAdmin()) {
            throw new BusinessException(MemberErrorCode.MEMBER_ADMIN_SUSPENSION);
        }
        member.suspend();
    }

    private static String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return "";
        }
        String composed = Normalizer.normalize(keyword, Normalizer.Form.NFC);
        return NOT_ALLOWED.matcher(composed).replaceAll("").toLowerCase(Locale.ROOT);
    }

    private static Collection<MemberStatus> parseStatuses(String status) {
        return switch (status == null ? "" : status.strip().toLowerCase(Locale.ROOT)) {
            case "all" -> List.of(MemberStatus.values());
            case "active" -> List.of(MemberStatus.ACTIVE);
            case "suspended" -> List.of(MemberStatus.SUSPENDED);
            default -> throw new BusinessException(MemberErrorCode.MEMBER_INVALID_STATUS_FILTER);
        };
    }
}
