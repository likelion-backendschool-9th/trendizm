import Link from "next/link";
import styles from "@/app/_components/auth.module.css";
import Icon from "@/components/Icon";

// 와이어프레임: 비밀번호 찾기 · 이메일 입력 (forgot-password)
// 필수값·이메일 형식 오류는 입력 필드 아래에 표시한다.

export default function ForgotPasswordPage() {
  return (
    <main className={styles.page}>
      <nav aria-label="경로" className="breadcrumb">
        <Link href="/">홈</Link>
        <Link href="/login">로그인</Link>
        <span aria-current="page">비밀번호 찾기</span>
      </nav>
      <h1 className={styles.title}>비밀번호 찾기</h1>
      <p className={styles.desc}>가입한 이메일로 비밀번호 재설정 링크를 보내드립니다.</p>

      {/* TODO: 재설정 링크 발송 요청 연결 후 /forgot-password/sent로 이동 */}
      <form className={styles.form}>
        <label className="field">
          <span className="field-label">가입한 이메일</span>
          <input className="input" type="email" name="email" placeholder="이메일 주소를 입력하세요" required />
          {/* 가입 여부를 알 수 없도록 계정이 있든 없든 같은 안내를 보여 준다. */}
          <span className="field-hint">계정 유무와 관계없이 동일한 발송 안내를 표시합니다.</span>
        </label>

        <button type="submit" className="btn btn-primary btn-lg btn-block">
          재설정 링크 보내기
        </button>
      </form>

      <p className={styles.foot}>
        <Link href="/login" className={styles.textLink}>
          <Icon name="arrow-left" size={14} strokeWidth={2} /> 로그인으로 돌아가기
        </Link>
      </p>
    </main>
  );
}
