package com.trendizm.backend.member.application.port.out;

import com.trendizm.backend.member.domain.entity.Member;
import com.trendizm.backend.member.domain.enums.Role;
import java.time.LocalDateTime;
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

    List<Member> findAllById(Iterable<Long> ids);

    /** email은 Member.normalizeEmail로 바꾼 값을 넘긴다 */
    Optional<Member> findByEmail(String email);

    /** 탈퇴 회원 포함. 익명화 전(탈퇴 30일 이내)에는 같은 이메일로 다시 가입할 수 없다. email은 normalizeEmail 값 */
    boolean existsByEmail(String email);

    boolean existsByNickname(String nickname);

    /** 탈퇴 회원 포함 */
    List<Member> findByRole(Role role);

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
