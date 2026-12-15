package com.trendizm.backend.member.application.port.in;

import com.trendizm.backend.global.error.BusinessException;
import com.trendizm.backend.global.error.CommonErrorCode;
import com.trendizm.backend.member.application.dto.MemberProfileResponse;
import com.trendizm.backend.member.application.event.MemberAnonymizedEvent;
import com.trendizm.backend.member.application.dto.MemberContactResponse;
import com.trendizm.backend.member.application.dto.MemberCredentialsResponse;
import com.trendizm.backend.member.application.dto.MemberResponse;
import com.trendizm.backend.member.application.dto.MembersMeResponse;
import com.trendizm.backend.member.application.dto.MemberProfileValueCountResponse;
import com.trendizm.backend.member.application.dto.MemberSuspensionResponse;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.dto.command.UpdateProfileCommand;
import com.trendizm.backend.member.application.exception.MemberErrorCode;
import com.trendizm.backend.member.application.port.MemberService;
import com.trendizm.backend.member.application.port.out.FurtherQuestionRepository;
import com.trendizm.backend.member.application.port.out.MemberRepository;
import com.trendizm.backend.member.application.port.out.MemberSanctionRepository;
import com.trendizm.backend.member.application.port.out.external.ProfileValueRow;
import com.trendizm.backend.member.application.port.out.UserProfileValueRepository;
import com.trendizm.backend.member.domain.FurtherQuestionCatalog;
import com.trendizm.backend.member.domain.entity.FurtherQuestion;
import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.enums.Role;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

@Slf4j
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberServiceImpl implements MemberService {

    /** countProfileValues·findNotWithdrawnMemberIds가 쿼리 하나에 넘기는 회원 id 수 */
    static final int PROFILE_COUNT_CHUNK = 1_000;

    /** 닉네임·이메일 검색으로 돌려주는 회원 id 상한. 충전 목록 검색이 회원 id를 무제한으로 넘기지 않게 한다 */
    static final int MAX_KEYWORD_MATCHES = 100;

    /** 다른 도메인에 넘기는 사용자화 정보 질문 (findProfiles) */
    private static final List<String> PROFILE_CODES = List.of(
            FurtherQuestionCatalog.AGE_GROUP, FurtherQuestionCatalog.GENDER, FurtherQuestionCatalog.MBTI);

    private final MemberRepository memberRepository;
    private final MemberSanctionRepository sanctionRepository;
    private final UserProfileValueRepository profileValueRepository;
    private final FurtherQuestionRepository furtherQuestionRepository;
    private final Clock clock;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate transactionTemplate;

    @Override
    public MemberResponse getMember(Long memberId) {
        return memberRepository.findById(memberId)
                .map(MemberResponse::from)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    @Override
    public boolean isNotificationEnabled(Long memberId) {
        return memberRepository.findById(memberId)
                .map(member -> member.isNotify() && !member.isWithdrawn() && findSuspension(memberId).isEmpty())
                .orElse(false);
    }

    @Override
    public Optional<MemberSuspensionResponse> findSuspension(Long memberId) {
        LocalDateTime now = LocalDateTime.ofInstant(clock.instant(), ZoneId.systemDefault());
        return sanctionRepository.findActive(List.of(memberId), now).stream()
                .findFirst()
                .map(MemberSuspensionResponse::from);
    }

    /**
     * 회원마다 트랜잭션을 따로 연다. 한 명의 처리(다른 도메인이 자료를 지우는 것 포함)가 실패해도 나머지는 끝난다.
     * NOT_SUPPORTED라서 바깥 트랜잭션 안에서 불러도 그 트랜잭션에 묶이지 않는다
     */
    @Override
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int anonymizeExpiredWithdrawals(Instant now) {
        LocalDateTime cutoff = LocalDateTime.ofInstant(now.minus(Member.RESTORE_PERIOD), ZoneId.systemDefault());
        List<Long> expiredIds = memberRepository.findByDeletedAtBeforeAndAnonymizedAtIsNull(cutoff).stream()
                .map(Member::getId)
                .toList();
        int count = 0;
        for (Long memberId : expiredIds) {
            try {
                if (Boolean.TRUE.equals(transactionTemplate.execute(status -> anonymize(memberId, now)))) {
                    count++;
                }
            } catch (RuntimeException e) {
                log.error("탈퇴 회원 익명화 실패. 다음 실행에서 다시 시도한다 memberId={}", memberId, e);
            }
        }
        return count;
    }

    /** 트랜잭션 안에서 잠그고 다시 읽어, 그사이 복구했거나 이미 익명화한 회원은 건너뛴다 */
    private boolean anonymize(Long memberId, Instant now) {
        Member member = memberRepository.findByIdForUpdate(memberId).orElse(null);
        if (member == null || !member.isWithdrawn() || member.isAnonymized()) {
            return false;
        }
        member.anonymize(now);
        // 연령대·성별 같은 사용자화 정보도 개인정보라 남기지 않는다
        profileValueRepository.deleteByUserId(memberId);
        eventPublisher.publishEvent(new MemberAnonymizedEvent(memberId));
        return true;
    }

    @Override
    public List<Long> getAdminIds() {
        return memberRepository.findByRole(Role.ADMIN).stream()
                .filter(member -> !member.isWithdrawn())
                .map(Member::getId)
                .toList();
    }

    @Override
    public Map<Long, MemberResponse> getMembers(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        return memberRepository.findAllById(memberIds).stream()
                .map(MemberResponse::from)
                .collect(Collectors.toMap(MemberResponse::id, Function.identity()));
    }

    @Override
    public Map<Long, MemberContactResponse> getMemberContacts(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        return memberRepository.findAllById(memberIds).stream()
                .map(MemberContactResponse::from)
                .collect(Collectors.toMap(MemberContactResponse::id, Function.identity()));
    }

    @Override
    public List<Long> findIdsByNicknameOrEmail(String keyword, int limit) {
        if (keyword == null || keyword.isBlank()) {
            return List.of();
        }
        int capped = Math.min(Math.max(limit, 1), MAX_KEYWORD_MATCHES);
        return memberRepository.findIdsByNicknameOrEmail(keyword,
                PageRequest.of(0, capped, Sort.by(Sort.Direction.DESC, "id")));
    }

    /** 회원 id를 PROFILE_COUNT_CHUNK개씩 나눠 조회한다(countProfileValues와 같은 이유: 쿼리 하나의 파라미터 수 제한) */
    @Override
    public List<Long> findNotWithdrawnMemberIds(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return List.of();
        }
        List<Long> ids = memberIds.stream().distinct().toList();
        List<Long> notWithdrawn = new ArrayList<>();
        for (int from = 0; from < ids.size(); from += PROFILE_COUNT_CHUNK) {
            notWithdrawn.addAll(memberRepository.findNotWithdrawnIdsByIdIn(
                    ids.subList(from, Math.min(from + PROFILE_COUNT_CHUNK, ids.size()))));
        }
        return notWithdrawn;
    }

    @Override
    public Map<Long, MemberProfileResponse> findProfiles(Collection<Long> memberIds) {
        if (memberIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Map<String, String>> labels = new HashMap<>();
        for (ProfileValueRow row : profileValueRepository.findProfileValues(memberIds, PROFILE_CODES)) {
            // 하나만 고르는 항목에 값이 여럿이면(질문을 여러 개 고르기에서 바꾼 경우 등) 먼저 저장한 값을 쓴다
            labels.computeIfAbsent(row.userId(), id -> new HashMap<>()).putIfAbsent(row.attribute(), row.value());
        }
        Map<Long, MemberProfileResponse> profiles = new HashMap<>();
        for (Long memberId : memberIds) {
            Map<String, String> answers = labels.getOrDefault(memberId, Map.of());
            profiles.put(memberId, new MemberProfileResponse(answers.get(FurtherQuestionCatalog.AGE_GROUP),
                    answers.get(FurtherQuestionCatalog.GENDER), answers.get(FurtherQuestionCatalog.MBTI)));
        }
        return profiles;
    }

    /**
     * 회원 id를 PROFILE_COUNT_CHUNK개씩 나눠 값을 읽어 센다. 나눈 묶음끼리 회원이 겹치지 않으므로 더해도 회원 수가 맞다.
     * (PostgreSQL은 쿼리 하나의 파라미터가 32767개까지라 후기가 많은 콘텐츠의 회원 id를 한 번에 넘길 수 없다)
     * 하나만 고르는 항목(further_questions.multiple = false)은 회원마다 먼저 저장한 값 하나만 센다. 질문을 여러 개 고르기에서 바꿨거나
     * 선택지 이름이 바뀌어 옛 값이 남은 회원이 두 번 세지지 않게 하려는 것이고, findProfiles와 같은 기준이다.
     * 여러 개 고르는 항목은 회원·항목·값이 unique라 값마다 한 번씩 센다. 탈퇴한 회원은 세지 않는다(사용자 화면 TOP5와 같은 기준, #11)
     */
    @Override
    public List<MemberProfileValueCountResponse> countProfileValues(Collection<Long> memberIds, Collection<String> attributes) {
        if (memberIds.isEmpty() || attributes.isEmpty()) {
            return List.of();
        }
        Set<String> singleChoice = furtherQuestionRepository.findAllByOrderBySortOrderAsc().stream()
                .filter(question -> !question.isMultiple())
                .map(FurtherQuestion::getCode)
                .collect(Collectors.toSet());
        List<Long> ids = memberIds.stream().distinct().toList();
        Map<List<String>, Long> counts = new HashMap<>();
        for (int from = 0; from < ids.size(); from += PROFILE_COUNT_CHUNK) {
            List<Long> chunk = ids.subList(from, Math.min(from + PROFILE_COUNT_CHUNK, ids.size()));
            Set<List<Object>> countedSingle = new HashSet<>();
            for (ProfileValueRow row : profileValueRepository.findActiveProfileValues(chunk, attributes)) {
                if (singleChoice.contains(row.attribute())
                        && !countedSingle.add(List.of(row.userId(), row.attribute()))) {
                    continue;
                }
                counts.merge(List.of(row.attribute(), row.value()), 1L, Long::sum);
            }
        }
        List<MemberProfileValueCountResponse> result = new ArrayList<>();
        counts.forEach((key, count) -> result.add(new MemberProfileValueCountResponse(key.get(0), key.get(1), count)));
        return result;
    }

    /** 탈퇴한 회원은 값이 남아 있어도(익명화 전 30일) 빈 목록이다. 여러 항목에서 같은 이름을 골랐으면(예: 취미·관심사의 게임) 한 번만 */
    @Override
    public List<String> findProfileValues(Long memberId, Collection<String> attributes) {
        if (attributes.isEmpty()) {
            return List.of();
        }
        return profileValueRepository.findActiveProfileValues(List.of(memberId), attributes).stream()
                .map(ProfileValueRow::value)
                .distinct()
                .toList();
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
    public Optional<MemberCredentialsResponse> findCredentials(String email) {
        return memberRepository.findByEmail(Member.normalizeEmail(email)).map(MemberCredentialsResponse::from);
    }

    @Override
    public MemberCredentialsResponse getCredentials(Long memberId) {
        return memberRepository.findById(memberId)
                .map(MemberCredentialsResponse::from)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
    }

    /** 조건과 변경을 쿼리 하나로 한다(MemberRepository.changePasswordIfUnchanged). 확인과 저장 사이에 바뀐 비밀번호를 덮어쓰지 않는다 */
    @Override
    @Transactional
    public boolean changePassword(Long memberId, String verifiedEncodedPassword, String encodedPassword,
            Instant changedAt) {
        return memberRepository.changePasswordIfUnchanged(memberId, verifiedEncodedPassword, encodedPassword,
                changedAt, LocalDateTime.ofInstant(changedAt, ZoneId.systemDefault())) == 1;
    }

    /**
     * 잠근 뒤에 상태를 읽는다. 같은 트랜잭션에서 미리 읽은 엔티티가 없어야 잠금 조회가 최신 값을 돌려준다
     * (호출하는 PasswordResetServiceImpl.confirmReset은 트랜잭션 밖이라 이 메서드가 새 트랜잭션에서 처음 읽는다)
     */
    @Override
    @Transactional
    public boolean resetPassword(Long memberId, String encodedPassword, Instant issuedAt, Instant changedAt) {
        Member member = memberRepository.findByIdForUpdate(memberId).orElse(null);
        if (member == null || member.isWithdrawn()) {
            return false;
        }
        Instant lastChanged = member.getCredentialsChangedAt();
        if (lastChanged != null && lastChanged.isAfter(issuedAt)) {
            return false;
        }
        member.changePassword(encodedPassword, changedAt);
        return true;
    }

    /**
     * 회원을 잠그고 이용 제한을 한 번 더 확인한다. 탈퇴와 제한이 함께 저장되면 회원은 제한 때문에 복구할 수 없고,
     * 관리자는 탈퇴한 회원이라 제한을 풀 수 없다. 제한(MemberAdminServiceImpl.sanction)도 같은 회원을 잠가서 차례로 처리된다
     */
    @Override
    @Transactional
    public boolean withdraw(Long memberId, String verifiedEncodedPassword, Instant withdrawnAt) {
        memberRepository.findByIdForUpdate(memberId)
                .orElseThrow(() -> new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND));
        if (findSuspension(memberId).isPresent()) {
            throw new BusinessException(MemberErrorCode.MEMBER_SANCTIONED);
        }
        // 비밀번호가 확인한 그대로인지는 DB 값으로 본다. 같은 트랜잭션에서 미리 읽은 엔티티는 옛 값일 수 있다(잠금 조회도 그 엔티티를 돌려준다)
        return memberRepository.withdrawIfUnchanged(memberId, verifiedEncodedPassword,
                LocalDateTime.ofInstant(withdrawnAt, ZoneId.systemDefault()), withdrawnAt) == 1;
    }

    @Override
    @Transactional
    public void restore(Long memberId) {
        if (memberRepository.restoreIfNotAnonymized(memberId) == 0) {
            throw new BusinessException(MemberErrorCode.MEMBER_NOT_FOUND);
        }
    }

    @Override
    public MembersMeResponse getProfile(Long memberId) {
        return MembersMeResponse.from(findActiveMember(memberId));
    }

    @Override
    @Transactional
    public MembersMeResponse updateProfile(Long memberId, UpdateProfileCommand command) {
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
        return MembersMeResponse.from(member);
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
