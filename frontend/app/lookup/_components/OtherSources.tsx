import Link from "next/link";
import styles from "@/app/lookup/_components/OtherSources.module.css";
import SourceAddress from "@/app/lookup/_components/SourceAddress";
import type { Meme } from "@/app/lookup/_lib/types";
import { lookupHref } from "@/lib/lookupLinks";
import { platformOf } from "@/lib/platform";

// 같은 단어의 다른 출처 문서. 콘텐츠 정보 카드 아래에 놓고, 누르면 그 문서의 의견을 본다. 없으면 아무것도 보이지 않는다.

export default function OtherSources({ memes }: { memes: Meme[] }) {
  if (memes.length === 0) {
    return null;
  }
  return (
    <nav aria-labelledby="other-sources" className={`card ${styles.card}`}>
      <h2 id="other-sources" className={styles.title}>
        다른 출처의 문서
      </h2>
      <ul className={`list-divided ${styles.list}`}>
        {memes.map((meme) => {
          const platform = platformOf(meme.sourceUrl);
          // 제목이 없으면 주소를 보인다. 주소를 보이지 않는 사이트(hideAddress)는 "페이스북 게시물"처럼 보인다
          const fallback = platform?.hideAddress ? (
            `${platform.label} 게시물`
          ) : (
            <SourceAddress url={meme.sourceUrl} mobileUrl={meme.sourceMobileUrl} />
          );
          return (
            <li key={meme.id}>
              <Link href={lookupHref(meme.word, { meme: meme.id })} className={styles.link}>
                <span className="truncate">{meme.title || fallback}</span>
                <span className={styles.site}>{platform?.label}</span>
              </Link>
            </li>
          );
        })}
      </ul>
    </nav>
  );
}
