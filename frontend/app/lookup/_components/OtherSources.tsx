import Link from "next/link";
import { platformOf } from "@/app/chat/_lib/format";
import styles from "@/app/lookup/_components/OtherSources.module.css";
import { lookupHref } from "@/app/lookup/_lib/links";
import type { Meme } from "@/app/lookup/_lib/types";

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
        {memes.map((meme) => (
          <li key={meme.id}>
            <Link href={lookupHref(meme.word, { meme: meme.id })} className={styles.link}>
              <span className="truncate">{meme.title || meme.sourceUrl.replace(/^https?:\/\//, "")}</span>
              <span className={styles.site}>{platformOf(meme.sourceUrl)?.label}</span>
            </Link>
          </li>
        ))}
      </ul>
    </nav>
  );
}
