package com.trendizm.backend.member.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.CommonErrorCode;
import com.trendizm.backend.member.application.dto.MemberCredentials;
import com.trendizm.backend.member.application.dto.MemberInfo;
import com.trendizm.backend.member.application.dto.MemberProfileResponse;
import com.trendizm.backend.member.application.dto.RegisterMemberCommand;
import com.trendizm.backend.member.application.dto.UpdateProfileCommand;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.enums.Role;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberServiceImpl implements MemberService {

    private final MemberRepository memberRepository;

    @Override
    public MemberInfo getMember(Long memberId) {
        return memberRepository.findById(memberId)
                .map(MemberInfo::from)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    @Override
    public boolean isNotificationEnabled(Long memberId) {
        return memberRepository.findById(memberId)
                .map(member -> member.isNotify() && !member.isWithdrawn() && !member.isSuspended())
                .orElse(false);
    }

    @Override
    @Transactional
    public int anonymizeExpiredWithdrawals(Instant now) {
        LocalDateTime cutoff = LocalDateTime.ofInstant(now.minus(Member.RESTORE_PERIOD), ZoneId.systemDefault());
        List<Member> expired = memberRepository.findByDeletedAtBeforeAndAnonymizedAtIsNull(cutoff);
        expired.forEach(member -> member.anonymize(now));
        return expired.size();
    }

    @Override
    public List<Long> getAdminIds() {
        return memberRepository.findByRole(Role.ADMIN).stream()
                .filter(member -> !member.isWithdrawn())
                .map(Member::getId)
                .toList();
    }

    @Override
    public Map<Long, MemberInfo> getMembers(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        return memberRepository.findAllById(memberIds).stream()
                .map(MemberInfo::from)
                .collect(Collectors.toMap(MemberInfo::id, Function.identity()));
    }

    @Override
    @Transactional
    public Long register(RegisterMemberCommand command) {
        if (!isEmailAvailable(command.email())) {
            throw new BusinessException(MemberErrorCode.DUPLICATE_EMAIL);
        }
        if (!isNicknameAvailable(command.nickname())) {
            throw new BusinessException(MemberErrorCode.DUPLICATE_NICKNAME);
        }
        Member member = Member.create(
                command.email(), command.encodedPassword(), command.nickname(), command.marketingAgreed());
        try {
            // 위 확인과 저장 사이에 다른 요청이 같은 값으로 가입하면 DB unique 제약에서 막힌다
            return memberRepository.saveAndFlush(member).getId();
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(MemberErrorCode.DUPLICATE_MEMBER);
        }
    }

    @Override
    public boolean isEmailAvailable(String email) {
        return !memberRepository.existsByEmail(Member.normalizeEmail(email));
    }

    @Override
    public boolean isNicknameAvailable(String nickname) {
        return !memberRepository.existsByNickname(nickname.strip());
    }

    @Override
    public Optional<MemberCredentials> findCredentials(String email) {
        return memberRepository.findByEmail(Member.normalizeEmail(email)).map(MemberCredentials::from);
    }

    @Override
    public MemberCredentials getCredentials(Long memberId) {
        return memberRepository.findById(memberId)
                .map(MemberCredentials::from)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    @Override
    @Transactional
    public void changePassword(Long memberId, String encodedPassword, Instant changedAt) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
        member.changePassword(encodedPassword, changedAt);
    }

    @Override
    @Transactional
    public void withdraw(Long memberId, Instant withdrawnAt) {
        findMember(memberId).withdraw(withdrawnAt);
    }

    @Override
    @Transactional
    public void restore(Long memberId) {
        findMember(memberId).restore();
    }

    private Member findMember(Long memberId) {
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    @Override
    public MemberProfileResponse getProfile(Long memberId) {
        return MemberProfileResponse.from(findActiveMember(memberId));
    }

    @Override
    @Transactional
    public MemberProfileResponse updateProfile(Long memberId, UpdateProfileCommand command) {
        Member member = findActiveMember(memberId);
        if (command.nickname() != null) {
            String nickname = command.nickname().strip();
            if (!nickname.equals(member.getNickname())) {
                if (memberRepository.existsByNickname(nickname)) {
                    throw new BusinessException(MemberErrorCode.DUPLICATE_NICKNAME);
                }
                member.changeNickname(nickname);
            }
        }
        member.changeSettings(command.notificationEnabled(), command.marketingAgreed());
        try {
            // 위 확인과 저장 사이에 다른 회원이 같은 닉네임으로 바꾸면 DB unique 제약에서 막힌다
            memberRepository.saveAndFlush(member);
        } catch (DataIntegrityViolationException e) {
            throw new BusinessException(MemberErrorCode.DUPLICATE_NICKNAME);
        }
        return MemberProfileResponse.from(member);
    }

    /** 로그인한 회원 본인. 없거나 탈퇴했으면 남은 액세스 토큰으로 부른 것이라 401로 응답한다 */
    private Member findActiveMember(Long memberId) {
        Member member = memberRepository.findById(memberId)
                .orElseThrow(() -> new BusinessException(CommonErrorCode.UNAUTHORIZED));
        if (member.isWithdrawn()) {
            throw new BusinessException(CommonErrorCode.UNAUTHORIZED);
        }
        return member;
    }
}
