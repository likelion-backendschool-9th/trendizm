package com.trendizm.backend.member.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.response.PageResponse;
import com.trendizm.backend.global.validation.TextPattern;
import com.trendizm.backend.member.application.dto.AdminMemberSanctionsResponse;
import com.trendizm.backend.member.application.dto.AdminMembersStatsResponse;
import com.trendizm.backend.member.application.dto.MemberAdminSummaryResponse;
import com.trendizm.backend.member.application.dto.command.SanctionMemberCommand;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberAdminService;
import com.trendizm.backend.member.application.port.in.lib.SanctionHistoryRules;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.application.port.out.MemberSanctionRepository;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.entity.MemberSanction;
import com.trendizm.backend.member.domain.enums.SanctionPeriod;
import com.trendizm.backend.member.domain.enums.SanctionReason;
import com.trendizm.backend.member.domain.enums.SanctionReleaseType;
import java.text.Normalizer;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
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
    private final MemberSanctionRepository sanctionRepository;
    private final Clock clock;

    @Override
    public PageResponse<MemberAdminSummaryResponse> getMembers(String status, String keyword, int page, int size) {
        String filter = parseStatus(status);
        LocalDateTime now = now();
        Page<Member> members = memberRepository.searchNotWithdrawn(!filter.equals("suspended"),
                !filter.equals("active"), now, normalizeKeyword(keyword), PageRequest.of(page, size, LATEST_FIRST));
        List<Long> ids = members.getContent().stream().map(Member::getId).toList();
        Map<Long, Long> sanctionIds = ids.isEmpty() ? Map.of() : sanctionRepository.findActive(ids, now).stream()
                .collect(Collectors.toMap(MemberSanction::getUserId, MemberSanction::getId, Math::max));
        return PageResponse.from(members, member -> toSummary(member, sanctionIds.get(member.getId())));
    }

    private static MemberAdminSummaryResponse toSummary(Member member, Long sanctionId) {
        return new MemberAdminSummaryResponse(member.getId(), member.getNickname(), member.getEmail(), member.isAdmin(),
                sanctionId, member.getCreatedAt());
    }

    @Override
    public AdminMembersStatsResponse getStats() {
        long total = memberRepository.countByDeletedAtIsNull();
        long suspended = memberRepository.countSuspended(now());
        return new AdminMembersStatsResponse(total, total - suspended, suspended);
    }

    @Override
    public AdminMemberSanctionsResponse getSanctions(Long memberId) {
        requireNotWithdrawn(memberRepository.findById(memberId));
        return SanctionHistoryRules.toResponse(sanctionRepository.findByUserIdOrderByStartedAtDescIdDesc(memberId), now());
    }

    /** 회원을 잠가서, 두 관리자가 동시에 제한해도 하나만 저장되게 한다 */
    @Override
    @Transactional
    public void sanction(SanctionMemberCommand command) {
        SanctionPeriod period = SanctionPeriod.fromSlug(command.period())
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_INVALID_SANCTION_PERIOD));
        SanctionReason reason = SanctionReason.fromSlug(command.reason())
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_INVALID_SANCTION_REASON));
        String detail = checkDetail(reason, command.detail());
        Member member = requireNotWithdrawn(memberRepository.findByIdForUpdate(command.memberId()));
        if (member.isAdmin()) {
            throw new BusinessException(MemberErrorCode.MEMBER_ADMIN_SUSPENSION);
        }
        // 잠금을 기다린 시간이 빠지지 않게 잠근 뒤에 시각을 읽는다
        LocalDateTime now = now();
        if (!sanctionRepository.findActive(List.of(member.getId()), now).isEmpty()) {
            throw new BusinessException(MemberErrorCode.MEMBER_ALREADY_SANCTIONED);
        }
        sanctionRepository.save(MemberSanction.create(
                member.getId(), reason, detail, now, period.endsAt(now), command.adminId()));
    }

    /** 회원을 잠가서, 두 관리자가 동시에 풀어도 먼저 푼 기록이 바뀌지 않게 한다. 변경 감지로 저장한다 */
    @Override
    @Transactional
    public void releaseSanction(Long memberId, Long sanctionId, Long adminId, String releaseType) {
        SanctionReleaseType type = SanctionReleaseType.fromSlug(releaseType)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_INVALID_RELEASE_TYPE));
        requireNotWithdrawn(memberRepository.findByIdForUpdate(memberId));
        MemberSanction sanction = sanctionRepository.findByIdAndUserId(sanctionId, memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_SANCTION_NOT_FOUND));
        LocalDateTime now = now();
        if (!sanction.isActive(now)) {
            throw new BusinessException(MemberErrorCode.MEMBER_SANCTION_ENDED);
        }
        sanction.release(type, adminId, now);
    }

    /** 제재 시각은 다른 칼럼(createdAt 등)처럼 서버 시간대의 시각으로 저장한다 */
    private LocalDateTime now() {
        return LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
    }

    private static Member requireNotWithdrawn(Optional<Member> member) {
        return member.filter(found -> !found.isWithdrawn())
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    private static String checkDetail(SanctionReason reason, String detail) {
        String normalized = MemberSanction.normalizeDetail(detail);
        if (normalized == null) {
            if (reason.requiresDetail()) {
                throw new BusinessException(MemberErrorCode.MEMBER_SANCTION_DETAIL_REQUIRED);
            }
            return null;
        }
        if (normalized.length() > MemberSanction.MAX_DETAIL_LENGTH || !normalized.matches(TextPattern.NO_CONTROL)) {
            throw new BusinessException(MemberErrorCode.MEMBER_INVALID_SANCTION_DETAIL);
        }
        return normalized;
    }

    private static String normalizeKeyword(String keyword) {
        if (keyword == null) {
            return "";
        }
        String composed = Normalizer.normalize(keyword, Normalizer.Form.NFC);
        return NOT_ALLOWED.matcher(composed).replaceAll("");
    }

    private static String parseStatus(String status) {
        String filter = status == null ? "" : status.strip().toLowerCase(Locale.ROOT);
        if (!List.of("all", "active", "suspended").contains(filter)) {
            throw new BusinessException(MemberErrorCode.MEMBER_INVALID_STATUS_FILTER);
        }
        return filter;
    }
}
