package com.trendizm.backend.member.application.port;

import com.trendizm.backend.member.application.dto.MemberContactResponse;
import com.trendizm.backend.member.application.dto.MemberCredentialsResponse;
import com.trendizm.backend.member.application.dto.MemberProfileResponse;
import com.trendizm.backend.member.application.dto.MemberResponse;
import com.trendizm.backend.member.application.dto.MembersMeResponse;
import com.trendizm.backend.member.application.dto.MemberProfileValueCountResponse;
import com.trendizm.backend.member.application.dto.MemberSuspensionResponse;
import com.trendizm.backend.member.application.dto.command.RegisterMemberCommand;
import com.trendizm.backend.member.application.dto.command.UpdateProfileCommand;
import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * 회원 유스케이스 (in 포트). 다른 도메인은 회원 정보를 이 인터페이스로만 가져간다.
 * 로그인(auth), 마이페이지 기능은 각 작업에서 메서드를 추가한다.
 */
public interface MemberService {

    /**
     * 알림을 받을 회원인지. 알림 수신을 켰고(users.notify) 탈퇴·이용 제한 상태가 아니면 true.
     * 없는 회원이면 예외 대신 false (알림은 만들지 않으면 그만이라서)
     */
    boolean isNotificationEnabled(Long memberId);

    /** 지금 걸려 있는 이용 제한. 제한 중이 아니면(기간이 끝났으면) empty. auth가 로그인·재발급을 막을 때 쓴다 */
    Optional<MemberSuspensionResponse> findSuspension(Long memberId);

    /**
     * 탈퇴한 지 30일(Member.RESTORE_PERIOD)이 지난 회원의 개인정보를 익명값으로 바꾼다. 바꾼 회원 수를 돌려준다.
     * 사용자화 정보(연령대·성별 등)도 지운다. 회원마다 MemberAnonymizedEvent를 발행해 본인만 보던 자료(챗봇 대화)도 함께 지운다. 실패한 회원은 그대로 두고 나머지를 계속한다.
     * 이미 익명화한 회원은 건너뛴다. 스케줄러(WithdrawnMemberAnonymizer)가 매일 새벽에 부른다
     */
    int anonymizeExpiredWithdrawals(Instant now);

    /** 관리자(role = ADMIN) 회원 id 목록. 관리자 알림(신고 누적 등)을 보낼 때 쓴다. 탈퇴한 관리자는 빠진다 */
    List<Long> getAdminIds();

    /** 탈퇴 회원도 반환한다(withdrawn = true). 없으면 MEMBER_NOT_FOUND */
    MemberResponse getMember(Long memberId);

    /**
     * 목록에 작성자 닉네임을 붙일 때 쓴다. 회원 id → 회원 정보. 없는 id는 결과에서 빠진다.
     * 예: Map<Long, MemberResponse> members = memberService.getMembers(userIds);
     *     members.get(comment.getUserId())
     */
    Map<Long, MemberResponse> getMembers(Collection<Long> memberIds);

    /**
     * 관리자 화면에 닉네임·이메일을 붙일 때 쓴다. getMembers는 이메일을 담지 않는다.
     * 회원 id → 닉네임·이메일. 없는 id는 결과에서 빠지고, 탈퇴 회원도 포함한다.
     * 예: memberService.getMemberContacts(userIds).get(chargeUserId)
     */
    Map<Long, MemberContactResponse> getMemberContacts(Collection<Long> memberIds);

    /**
     * 닉네임이나 이메일에 keyword가 들어간 회원 id. 탈퇴 회원도 포함한다. 대소문자는 구분하지 않는다.
     * 최근 가입한 회원(id가 큰 회원)부터 최대 limit개까지 주고, limit가 100을 넘으면 100개만 준다. keyword가 비었으면 빈 목록.
     * 예: 관리자 충전 목록에서 회원 검색으로 충전을 찾을 때
     */
    List<Long> findIdsByNicknameOrEmail(String keyword, int limit);

    /**
     * memberIds 중 탈퇴하지 않은 회원의 id만 돌려준다. 이용 제한(정지)된 회원은 포함한다(MemberStatus·관리자 목록의 active와 다르다). 없는 id는 빠지고, 같은 id는 한 번만 담는다. 순서는 보장하지 않는다.
     * 회원 정보 전체가 필요 없고 탈퇴 회원만 거를 때 쓴다(getMembers보다 가볍다). id가 많아도 나눠 조회한다
     * 예: 평점 상세의 공통 특성 TOP5에서 후기 작성자 중 탈퇴 회원 빼기
     */
    List<Long> findNotWithdrawnMemberIds(Collection<Long> memberIds);

    /**
     * 회원들의 사용자화 정보(연령대·성별·MBTI, #142). 요청한 id마다 하나씩 돌려준다.
     * 답하지 않았거나 "선택 안 함"류를 고른 항목, 없는 회원은 null(MemberProfileResponse.EMPTY)이다.
     * 예: 평점 집단 특성 TOP5, 추천 아이템의 등록자 연령대·성별
     */
    Map<Long, MemberProfileResponse> findProfiles(Collection<Long> memberIds);

    /**
     * 회원들이 항목(attributes, 예: ageGroup·hobbies)마다 고른 값별 회원 수. 순서는 보장하지 않는다.
     * 답하지 않았거나 "선택 안 함"류를 고른 회원, 없는 회원, 탈퇴한 회원은 세지 않는다. 여러 개 고르는 항목은 값마다 세고,
     * 하나만 고르는 항목은 회원마다 먼저 저장한 값 하나만 센다(findProfiles와 같은 기준).
     * 참여자가 적으면 숫자로 회원이 짐작될 수 있어, 사용자 화면에 보일 때는 부르는 쪽이 적은 경우를 숨긴다
     * 예: 관리자 평점 관리에서 콘텐츠에 좋아요한 회원들의 특성
     */
    List<MemberProfileValueCountResponse> countProfileValues(Collection<Long> memberIds, Collection<String> attributes);

    /**
     * 회원 한 명이 항목(attributes, 예: hobbies·interests)에서 고른 값. 선택지 이름 그대로이고 먼저 저장한 값부터, 같은 값은 한 번만.
     * 답하지 않았거나 "선택 안 함"류만 고른 항목은 값이 없다. 없는 회원, 탈퇴한 회원은 빈 목록이다.
     * 예: 피드 공개 목록에 회원 취향과 이름이 같은 클러스터의 피드를 함께 보여 줄 때
     */
    List<String> findProfileValues(Long memberId, Collection<String> attributes);

    /**
     * 회원을 등록하고 id를 돌려준다.
     * 이메일이 이미 있으면 DUPLICATE_EMAIL, 닉네임이 이미 있으면 DUPLICATE_NICKNAME,
     * 동시에 같은 값으로 가입해 DB에서 막히면 DUPLICATE_MEMBER
     */
    Long register(RegisterMemberCommand command);

    /** 가입에 쓸 수 있는 이메일인지. 대소문자·앞뒤 공백은 무시한다 */
    boolean isEmailAvailable(String email);

    /** 가입에 쓸 수 있는 닉네임인지. 앞뒤 공백은 무시한다 */
    boolean isNicknameAvailable(String nickname);

    /**
     * 로그인 확인용. auth(로그인)에서만 호출한다. 대소문자·앞뒤 공백은 무시하고 찾는다.
     * 탈퇴 회원도 반환하므로(withdrawn = true) 호출하는 쪽에서 거른다.
     */
    Optional<MemberCredentialsResponse> findCredentials(String email);

    /**
     * 비밀번호 변경 전 현재 비밀번호 확인용. auth에서만 호출한다.
     * 탈퇴 회원도 반환한다(withdrawn = true). 없으면 MEMBER_NOT_FOUND
     */
    MemberCredentialsResponse getCredentials(Long memberId);

    /**
     * 비밀번호를 바꾸고 바꾼 시각을 기록한다. encodedPassword는 암호화한 값이어야 한다. 바꿨으면 true.
     * 현재 비밀번호 확인 같은 검사는 auth가 먼저 하고, 그때 확인한 암호화 값을 verifiedEncodedPassword로 넘긴다.
     * 그 뒤 다른 요청(비밀번호 찾기 등)이 비밀번호를 바꿨거나, 회원이 없거나 탈퇴했으면 바꾸지 않고 false
     */
    boolean changePassword(Long memberId, String verifiedEncodedPassword, String encodedPassword, Instant changedAt);

    /**
     * 비밀번호 찾기의 재설정. 회원을 잠그고 확인한 뒤 바꾼다. 바꿨으면 true.
     * 회원이 없거나 탈퇴(익명화 포함)했거나, 링크를 만든 시각(issuedAt) 뒤에 비밀번호가 바뀌었으면(마이페이지 변경, 다른 링크로 재설정)
     * 바꾸지 않고 false. 이용 제한 중이어도 바꾼다(PasswordResetService 참고). auth에서만 호출한다
     */
    boolean resetPassword(Long memberId, String encodedPassword, Instant issuedAt, Instant changedAt);

    /** 마이페이지 내 정보. 회원이 없거나 탈퇴했으면 UNAUTHORIZED(남은 토큰으로 부른 경우) */
    MembersMeResponse getProfile(Long memberId);

    /**
     * 마이페이지 내 정보 수정. command의 null 항목은 그대로 둔다.
     * 다른 회원이 쓰는 닉네임이면 DUPLICATE_NICKNAME(409), 회원이 없거나 탈퇴했으면 UNAUTHORIZED
     */
    MembersMeResponse updateProfile(Long memberId, UpdateProfileCommand command);

    /**
     * 탈퇴(소프트 삭제). 탈퇴했으면 true. 비밀번호·이용 제한·관리자 확인은 auth가 먼저 하고, 확인한 암호화 비밀번호를 넘긴다.
     * 없으면 MEMBER_NOT_FOUND. auth가 확인한 뒤 이용이 제한됐으면 탈퇴하지 않고 MEMBER_SANCTIONED(403).
     * 그 뒤 비밀번호가 바뀌었거나(비밀번호 찾기 등) 이미 탈퇴했으면 탈퇴하지 않고 false
     */
    boolean withdraw(Long memberId, String verifiedEncodedPassword, Instant withdrawnAt);

    /** 탈퇴 취소. 복구 기간 확인은 auth가 먼저 한다. 없거나 그사이 익명화됐으면 MEMBER_NOT_FOUND */
    void restore(Long memberId);
}
