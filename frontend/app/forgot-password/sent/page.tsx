import Link from "next/link";
import styles from "@/app/_components/auth.module.css";
import Icon from "@/components/Icon";

// 와이어프레임: 비밀번호 찾기 · 발송 안내 (forgot-password/sent)
// 가입 여부를 알 수 없도록 계정이 있든 없든 이 화면을 보여 준다. 링크는 30분 동안 한 번만 쓸 수 있고(PasswordResetService),
// 다시 요청하면 앞의 링크는 쓸 수 없다. 재요청은 1분에 한 번, 하루 5번까지다.

export default function ForgotPasswordSentPage() {
  return (
    <main className={styles.page}>
      <nav aria-label="경로" className="breadcrumb">
        <Link href="/">홈</Link>
        <Link href="/login">로그인</Link>
        <Link href="/forgot-password">비밀번호 찾기</Link>
      </nav>
      <div aria-hidden className={styles.symbol}>
        <Icon name="check" size={28} strokeWidth={2} />
      </div>
      <h1 className={styles.title}>메일을 확인해 주세요</h1>
      <p className={styles.desc}>입력한 이메일 주소로 재설정 안내를 요청했습니다.</p>

      <section className={`panel ${styles.guide}`}>
        <h2>재설정 안내를 확인해 주세요</h2>
        <p>
          메일이 보이지 않으면 스팸함도 확인해 주세요.
          <br />
          메일의 링크를 열어 새 비밀번호를 설정할 수 있습니다. 링크는 30분 동안 한 번만 쓸 수 있어요.
          <br />
          다시 요청하면 앞에 받은 링크는 쓸 수 없어요.
        </p>
      </section>

      <div className={styles.actions}>
        <Link href="/login" className="btn btn-primary btn-lg btn-block">
          로그인으로 돌아가기
        </Link>
        <Link href="/forgot-password" className="btn btn-ghost btn-block">
          다른 이메일 입력하기
        </Link>
      </div>
    </main>
  );
}
