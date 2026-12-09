package com.trendizm.backend.member.application.port.out;

import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.enums.Role;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;

/**
 * 구현체는 adapter/out/persistence/JpaMemberRepository (Spring Data가 자동 구현).
 * 탈퇴 회원도 조회된다. 활동 중인 회원만 필요하면 member.isWithdrawn()으로 거른다.
 */
public interface MemberRepository {

    Member save(Member member);

    /** 바로 DB에 반영한다. 동시에 같은 이메일·닉네임으로 가입하면 여기서 DataIntegrityViolationException이 난다 */
    Member saveAndFlush(Member member);

    Optional<Member> findById(Long id);

    /** 회원을 잠가서 읽는다. 익명화가 복구와 겹치지 않게 할 때 쓴다 */
    Optional<Member> findByIdForUpdate(Long id);

    /**
     * 탈퇴를 취소한다. 이미 익명화한 회원은 그대로 둔다. 바꾼 행 수(0 또는 1)를 돌려준다.
     * 읽은 뒤 저장하면 그 사이 익명화가 끝났을 때 활동 중인데 이메일·비밀번호는 지워진 계정이 되므로, 조건과 변경을 한 번에 한다
     */
    int restoreIfNotAnonymized(Long id);

    /**
     * 비밀번호가 아직 verifiedPassword(auth가 현재 비밀번호를 확인한 그 값)일 때만 바꾼다. 탈퇴 회원은 바꾸지 않는다. 바꾼 행 수(0 또는 1).
     * 확인한 뒤 저장하기 전에 다른 요청(비밀번호 찾기, 다른 기기의 변경)이 비밀번호를 바꿨으면 0이다.
     * 읽은 엔티티를 고쳐 저장하지 않고 조건과 변경을 한 번에 한다(같은 트랜잭션에서 미리 읽은 엔티티가 옛 값이어도 DB 값으로 비교한다).
     * 일괄 UPDATE는 자동 수정 시각(@LastModifiedDate)을 채우지 않아서 updatedAt을 함께 넘긴다
     */
    int changePasswordIfUnchanged(Long id, String verifiedPassword, String newPassword, Instant changedAt,
                                  LocalDateTime updatedAt);

    /**
     * 비밀번호가 아직 verifiedPassword일 때만 탈퇴로 바꾼다(Member.withdraw와 같은 값: 탈퇴 시각, 비밀번호 변경 시각. 수정 시각은 탈퇴 시각). 바꾼 행 수(0 또는 1).
     * 이미 탈퇴했거나, 확인한 뒤 비밀번호가 바뀌었으면 0이다
     */
    int withdrawIfUnchanged(Long id, String verifiedPassword, LocalDateTime deletedAt, Instant changedAt);

    List<Member> findAllById(Iterable<Long> ids);

    /** ids 중 탈퇴하지 않은 회원의 id만(이용 제한된 회원 포함). 없는 id는 빠진다. 회원 정보 전체 대신 id만 읽는다 */
    List<Long> findNotWithdrawnIdsByIdIn(Collection<Long> ids);

    /** email은 Member.normalizeEmail로 바꾼 값을 넘긴다 */
    Optional<Member> findByEmail(String email);

    /** 탈퇴 회원 포함. 익명화 전(탈퇴 30일 이내)에는 같은 이메일로 다시 가입할 수 없다. email은 normalizeEmail 값 */
    boolean existsByEmail(String email);

    boolean existsByNickname(String nickname);

    /** 탈퇴 회원 포함 */
    List<Member> findByRole(Role role);

    /**
     * 닉네임이나 이메일에 keyword가 들어간 회원 id. 탈퇴 회원도 포함한다. 대소문자는 구분하지 않고, %·_는 글자 그대로 찾는다.
     * pageable로 개수를 제한한다
     */
    List<Long> findIdsByNicknameOrEmail(String keyword, Pageable pageable);

    /** cutoff보다 먼저 탈퇴했고 아직 익명화하지 않은 회원. 익명화 스케줄러가 쓴다 */
    List<Member> findByDeletedAtBeforeAndAnonymizedAtIsNull(LocalDateTime cutoff);

    /**
     * 탈퇴하지 않은 회원 중 닉네임이나 이메일에 keyword가 들어간 회원(관리자 검색). 대소문자는 구분하지 않고, %·_는 글자 그대로 찾는다.
     * keyword가 빈 글자면 거르지 않는다. active는 활성 회원을, suspended는 now에 이용이 제한된 회원을 넣을지다
     */
    Page<Member> searchNotWithdrawn(boolean active, boolean suspended, LocalDateTime now, String keyword,
                                    Pageable pageable);

    /** 탈퇴하지 않은 회원 수 */
    long countByDeletedAtIsNull();

    /** 탈퇴하지 않은 회원 중 now에 이용이 제한된 회원 수 */
    long countSuspended(LocalDateTime now);
}
