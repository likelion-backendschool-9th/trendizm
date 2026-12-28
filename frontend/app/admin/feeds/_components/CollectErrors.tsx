import type { ReactNode } from "react";
import styles from "@/app/admin/feeds/_components/Collect.module.css";
import { formatCount } from "@/app/admin/_lib/format";
import { COLLECT_STAGE_LABEL, platformLabel } from "@/app/admin/feeds/_lib/display";
import type { FeedCollectProgress } from "@/app/admin/feeds/_lib/types";

// 수집에서 빠진 영상. 파이프라인이 처리하지 못한 영상은 이유별로 묶고, 저장하지 못한 줄은 한 줄씩 보인다.
export default function CollectErrors({ progress }: { progress: FeedCollectProgress }) {
  const { pipelineErrorReasons: reasons, pipelineErrorCount, failed, failedCount } = progress;
  const unlisted = pipelineErrorCount - reasons.reduce((sum, item) => sum + item.count, 0);

  return (
    <>
      {pipelineErrorCount > 0 && (
        <section className={styles.errors}>
          <ErrorTitle count={pipelineErrorCount}>처리하지 못한 영상</ErrorTitle>
          {reasons.length > 0 && (
            <div className="table-wrap">
              <table className={`table ${styles.errorTable}`}>
                <thead>
                  <tr>
                    <th scope="col">이유</th>
                    <th scope="col">단계</th>
                    <th scope="col">건수</th>
                  </tr>
                </thead>
                <tbody>
                  {reasons.map((item) => (
                    <tr key={`${item.stage}-${item.reason}`}>
                      <td>{withCode(item.reason)}</td>
                      <td>{COLLECT_STAGE_LABEL[item.stage]}</td>
                      <td>{formatCount(item.count)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
          {unlisted > 0 && (
            <p className="field-hint">
              {reasons.length > 0 ? "많은 이유부터 보여요. " : ""}
              {formatCount(unlisted)}건의 이유는 결과 폴더의 errors.json에 있어요.
            </p>
          )}
        </section>
      )}
      {failedCount > 0 && (
        <section className={styles.errors}>
          <ErrorTitle count={failedCount}>저장하지 못한 줄</ErrorTitle>
          <div className="table-wrap">
            <table className="table">
              <thead>
                <tr>
                  <th scope="col">줄</th>
                  <th scope="col">플랫폼</th>
                  <th scope="col">영상 ID</th>
                  <th scope="col">이유</th>
                </tr>
              </thead>
              <tbody>
                {failed.map((row) => (
                  <tr key={`${row.line}-${row.platform}-${row.externalId}`}>
                    <td>{row.line}</td>
                    <td>{platformLabel(row.platform)}</td>
                    <td className="truncate">{row.externalId}</td>
                    <td>{row.reason}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {failedCount > failed.length && (
            <p className="field-hint">실패한 줄은 최대 100개만 보여요. 전체 {formatCount(failedCount)}건이에요.</p>
          )}
        </section>
      )}
    </>
  );
}

function ErrorTitle({ children, count }: { children: ReactNode; count: number }) {
  return (
    <h4 className={styles.errorTitle}>
      {children} <span className="text-danger num">{formatCount(count)}건</span>
    </h4>
  );
}

/**
 * 이유의 응답 JSON("{"부터 마지막 "}"까지)과 "(type Image)"의 괄호 안을 코드 모양으로 감싼다. 문구는 바꾸지 않는다.
 * 파이프라인이 이유를 300자에서 자르므로 "}"가 없을 수 있다. 그때는 끝까지 코드로 본다
 */
function withCode(reason: string): ReactNode {
  const match = /\{(?:.*\}|.*$)|(?<=\()type \w+(?=\))/.exec(reason);
  if (!match) return reason;
  return (
    <>
      {reason.slice(0, match.index)}
      <code className={styles.code}>{match[0]}</code>
      {reason.slice(match.index + match[0].length)}
    </>
  );
}
