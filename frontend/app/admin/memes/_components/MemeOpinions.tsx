"use client";

import { useEffect, useState } from "react";
import VisibilityModal from "@/app/admin/components/VisibilityModal";
import { formatCount } from "@/app/admin/_lib/format";
import type { AdminMeme, AdminMemeInterpretation } from "@/app/admin/memes/_lib/types";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";
import styles from "./MemeTable.module.css";

const LAST_PUBLIC_HINT =
  "이 의견을 숨기면 문서에 공개 의견이 남지 않습니다. 출처 링크가 문제라면 문서 [숨김]을 쓰세요.";

// 선택한 밈의 의견. 문서를 고르면 관리자 의견 목록을 받고, 줄마다 숨기거나 숨김을 푼다.
// 숨긴 문서는 의견을 부르지 않는다. 문서를 자동으로 숨기지는 않는다.
export default function MemeOpinions({
  meme,
  onChanged,
}: {
  meme: AdminMeme;
  /** 숨김·해제에 성공하면 안내 문구를 넘긴다. 목록 숫자 갱신은 부모가 한다 */
  onChanged: (message: string) => void;
}) {
  const [reload, setReload] = useState(0);
  // 받은 목록은 문서 id로 묶는다. 숨김·해제 뒤 같은 문서를 다시 받는 동안에는 이전 줄을 그대로 보여 준다.
  // 요청마다 비우면 확인 창이 초점을 돌려준 [숨김] 버튼이 "불러오는 중"으로 바뀌며 사라져 초점이 body로 빠진다.
  const [loaded, setLoaded] = useState<{ memeId: number; rows: AdminMemeInterpretation[] } | null>(null);
  const [failed, setFailed] = useState<{ key: string; message: string } | null>(null);
  const [changing, setChanging] = useState<AdminMemeInterpretation | null>(null);
  const [opened, setOpened] = useState(0);
  const requestKey = meme.status === "hidden" ? null : `${meme.id}:${reload}`;

  useEffect(() => {
    if (requestKey === null) {
      return;
    }
    let cancelled = false;
    apiFetch<AdminMemeInterpretation[]>(`/api/admin/memes/${meme.id}/interpretations`)
      .then((rows) => {
        if (!cancelled) setLoaded({ memeId: meme.id, rows });
      })
      .catch((caught) => {
        if (!cancelled) {
          setFailed({
            key: requestKey,
            message: caught instanceof ApiError ? caught.message : "의견을 불러오지 못했어요. 잠시 후 다시 시도해 주세요.",
          });
        }
      });
    return () => {
      cancelled = true;
    };
  }, [meme.id, requestKey]);

  const opinions = loaded?.memeId === meme.id ? loaded.rows : null;
  const error = failed?.key === requestKey ? failed.message : "";

  if (meme.status === "hidden") {
    return (
      <section className={`card card-pad ${styles.opinions}`}>
        <h3 className={styles.opinionTitle}>의견</h3>
        <p className={styles.opinionEmpty}>문서를 숨긴 상태예요.</p>
      </section>
    );
  }

  const publicCount = opinions?.filter((opinion) => opinion.status === "public").length ?? 0;
  const lastPublic = changing !== null && changing.status === "public" && publicCount === 1;

  function afterChange(opinion: AdminMemeInterpretation) {
    const hiding = opinion.status === "public";
    const done = hiding ? `‘${opinion.meaning}’ 의견을 숨겼어요.` : `‘${opinion.meaning}’ 의견의 숨김을 해제했어요.`;
    const review = hiding && meme.ai ? " AI가 다시 검토하고 있어요. 잠시 뒤 표시가 바뀔 수 있어요." : "";
    setReload((count) => count + 1);
    onChanged(`${done}${review}`);
  }

  return (
    <section className={`card card-pad ${styles.opinions}`}>
      <h3 className={styles.opinionTitle}>의견</h3>
      {error ? (
        <p role="alert" className={styles.opinionEmpty}>
          {error}
        </p>
      ) : opinions === null ? (
        <p className={styles.opinionEmpty}>의견을 불러오는 중이에요.</p>
      ) : opinions.length === 0 ? (
        <p className={styles.opinionEmpty}>등록된 의견이 없어요.</p>
      ) : (
        <ul className={styles.opinionList}>
          {opinions.map((opinion) => {
            const hidden = opinion.status === "hidden";
            return (
              <li key={opinion.id} className={`${styles.opinion} ${hidden ? styles.opinionHidden : ""}`}>
                <div className={styles.opinionBody}>
                  <p className={styles.opinionHeading}>
                    <span>{opinion.meaning}</span>
                    {opinion.aiReviewed && <span className="badge badge-ai">AI 검토</span>}
                  </p>
                  <p className="clamp-2">{opinion.content}</p>
                  <p className={styles.opinionMeta}>
                    {opinion.authorNickname} · 동의 {formatCount(opinion.agreeCount)} · 비동의{" "}
                    {formatCount(opinion.disagreeCount)} · {hidden ? "숨김" : "공개"}
                  </p>
                </div>
                <button
                  type="button"
                  className="btn btn-secondary btn-sm"
                  onClick={() => {
                    setChanging(opinion);
                    setOpened((count) => count + 1);
                  }}
                >
                  {hidden ? "숨김 해제" : "숨김"}
                </button>
              </li>
            );
          })}
        </ul>
      )}
      <VisibilityModal
        key={opened}
        target={changing}
        api="/api/admin/moderation/meme-interpretations"
        noun="의견"
        owner="의견을 쓴 회원"
        hideHint={lastPublic ? LAST_PUBLIC_HINT : undefined}
        describe={(opinion) => ({ id: opinion.id, hidden: opinion.status === "hidden", name: opinion.meaning })}
        onClose={() => setChanging(null)}
        onDone={afterChange}
      />
    </section>
  );
}
