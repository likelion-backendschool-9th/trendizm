package com.trendizm.backend.auth.application.port;

/**
 * 비밀번호 찾기(로그인 없이 메일 링크로 비밀번호 재설정). 순서: 링크 받기(requestReset) → 메일의 링크에서 새 비밀번호 저장(confirmReset).
 * 재설정 토큰은 Redis에만 30분 두고(해시만), DB에는 남기지 않는다.
 * 이용 제한 중인 회원도 재설정할 수 있다. 제한은 활동을 막는 것이고 재설정은 계정 주인을 되찾는 일이라서다
 * (예: 해킹당한 계정이 광고 글로 제한되면 주인이 비밀번호부터 바꿔야 한다). 바꿔도 제한 중에는 로그인이 막힌다.
 * 마이페이지의 비밀번호 변경(AuthService.changePassword)은 로그인한 상태의 이용이라 제한 중에는 막는다.
 */
public interface PasswordResetService {

    /**
     * 가입한 이메일이면 재설정 링크를 메일로 보낸다. 가입 여부가 드러나지 않게, 계정이 없거나 탈퇴했어도 똑같이 성공으로 끝난다.
     * 메일은 응답을 늦추지 않게(응답 시간으로 가입 여부가 드러나지 않게) 다른 스레드에서 보낸다. 그래서 발송 실패는 알리지 못한다.
     * 다시 요청하면 앞의 링크는 쓸 수 없다.
     * 같은 이메일로 1분 안에 다시 요청하면 PASSWORD_RESET_COOLDOWN(429), 하루 5번을 넘으면 PASSWORD_RESET_LIMIT(429).
     * 같은 IP에서 하루에 요청할 수 있는 메일 수(가입 인증번호와 합쳐 센다)를 넘으면 MAIL_IP_LIMIT(429).
     * 이 세 제한은 계정이 없는 이메일에도 똑같이 건다(IP 수는 회원을 찾기 전에 센다).
     * clientIp는 요청한 사람의 IP(proxy가 넘긴 X-Real-IP)다. 없으면 IP별 제한을 건너뛴다(로컬 실행·테스트)
     */
    void requestReset(String email, String clientIp);

    /**
     * 링크의 토큰으로 비밀번호를 바꾼다. 토큰은 한 번만 쓸 수 있다. 바꾸면 모든 기기에서 다시 로그인해야 한다.
     * 토큰이 없거나 30분이 지났거나 이미 썼거나 더 새 링크가 있으면, 또는 링크를 받은 뒤 회원이 탈퇴했거나
     * 비밀번호가 바뀌었으면 PASSWORD_RESET_TOKEN_INVALID(400)
     */
    void confirmReset(String token, String newPassword);
}
