"use client";

import { useRef, useState, type FormEvent } from "react";
import styles from "@/app/admin/ranking/_components/RankingTools.module.css";
import type { RankingImportResult, RankingServerCsv } from "@/app/admin/ranking/_lib/types";
import type { RankingPlatform } from "@/app/ranking/_lib/types";
import Icon from "@/components/Icon";
import { apiFetch } from "@/lib/api/client";
import { ApiError, type FieldError } from "@/lib/api/types";

/** 백엔드 RankingCsvReader.MAX_BYTES. 넘는 파일은 보내기 전에 막는다 */
const MAX_BYTES = 5 * 1024 * 1024;
/** 줄별 안내(틀린 줄, 건너뛴 줄, 합친 키워드)를 한 번에 보여 줄 최대 개수 */
const MAX_LINES = 20;

type RankingCsvUploadProps = {
  /** 순위 편집판에서 고른 플랫폼. '서버에서 최신 스냅샷 가져오기'는 이 플랫폼의 수집 결과를 가져온다 */
  platform: RankingPlatform | null;
  /** 업로드가 끝나 새 스냅샷이 저장됐을 때 */
  onImported: () => void;
};

type UploadError = { message: string; lines: FieldError[] };

/** 플랫폼 탭 하나의 상태 */
type TabState = {
  file: File | null;
  /** 서버에서 가져온 파일이면 그 수집 결과 폴더 이름. 어느 수집분을 올리는지 파일 이름 앞에 보인다 */
  serverFolder: string | null;
  /** 이 탭에서 진행 중인 요청 */
  busy: "fetching" | "uploading" | null;
  result: RankingImportResult | null;
  error: UploadError | null;
};

const EMPTY_TAB: TabState = { file: null, serverFolder: null, busy: null, result: null, error: null };

// 순위 CSV 업로드 (POST /api/admin/rankings).
// 본문은 CSV 파일 내용 그대로, Content-Type: text/csv로 보낸다. 백엔드가 multipart를 받지 않는다(RankingAdminController).
// 틀린 줄이 있으면 아무것도 저장되지 않고, 줄 번호와 이유가 errors로 온다.
// 올릴 파일은 두 곳에서 고른다.
// - 파일 고르기: 내 컴퓨터의 CSV
// - 서버에서 최신 스냅샷 가져오기(GET /api/admin/rankings/server?platform=): 서버의 수집 결과 폴더 중
//   ranking_{platform}_{YYYYMMDD}_{HHmmss}가 가장 늦은 폴더의 CSV. 가져오기만 하고, 저장은 '업로드'를 눌러야 한다
// 고른 파일·결과·오류는 순위 편집판의 플랫폼 탭마다 따로 남는다. 탭을 옮기면 그 탭의 것만 보인다(새로 고치면 모두 지워진다).
// 요청이 끝나면 그 요청을 시작한 탭에 남기므로, 기다리는 사이 다른 탭으로 옮겨도 섞이지 않는다.
// 저장되는 플랫폼은 탭이 아니라 CSV의 platform 열이 정한다. 탭은 결과를 어디에 보일지만 정한다.
export default function RankingCsvUpload({ platform, onImported }: RankingCsvUploadProps) {
  const inputRef = useRef<HTMLInputElement>(null);
  // 플랫폼 slug → 그 탭의 상태
  const [tabs, setTabs] = useState<Record<string, TabState>>({});
  const slug = platform?.slug ?? null;
  const { file, serverFolder, busy, result, error } = (slug ? tabs[slug] : undefined) ?? EMPTY_TAB;
  const fetching = busy === "fetching";
  const uploading = busy === "uploading";

  function update(key: string, patch: Partial<TabState>) {
    setTabs((prev) => ({ ...prev, [key]: { ...(prev[key] ?? EMPTY_TAB), ...patch } }));
  }

  function choose(key: string, next: File | undefined, folder: string | null = null) {
    if (!next) {
      return;
    }
    update(key, {
      file: next,
      serverFolder: folder,
      result: null,
      error: next.size > MAX_BYTES ? { message: "CSV가 너무 큽니다. 5MB 이하로 올려 주세요.", lines: [] } : null,
    });
  }

  async function fetchFromServer() {
    if (!platform || busy) {
      return;
    }
    const key = platform.slug;
    update(key, { busy: "fetching", result: null, error: null });
    try {
      const query = new URLSearchParams({ platform: key });
      const latest = await apiFetch<RankingServerCsv>(`/api/admin/rankings/server?${query}`);
      choose(key, new File([latest.csv], latest.filename, { type: "text/csv" }), latest.folder);
    } catch (caught) {
      update(key, {
        error: {
          message:
            caught instanceof ApiError ? caught.message : "서버의 CSV를 가져오지 못했습니다. 잠시 후 다시 시도해 주세요.",
          lines: [],
        },
      });
    } finally {
      update(key, { busy: null });
    }
  }

  async function upload(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!slug || !file || file.size > MAX_BYTES || busy) {
      return;
    }
    const key = slug;
    update(key, { busy: "uploading", result: null, error: null });
    try {
      const imported = await apiFetch<RankingImportResult>("/api/admin/rankings", {
        method: "POST",
        headers: { "Content-Type": "text/csv" },
        body: file,
      });
      update(key, { result: imported, file: null, serverFolder: null });
      onImported();
    } catch (caught) {
      update(key, {
        error:
          caught instanceof ApiError
            ? { message: caught.message, lines: caught.errors }
            : { message: "CSV를 올리지 못했습니다. 잠시 후 다시 시도해 주세요.", lines: [] },
      });
    } finally {
      update(key, { busy: null });
    }
  }

  return (
    <section className={`card card-pad ${styles.tool}`}>
      <div>
        <h3 className={styles.title}>순위 CSV 업로드</h3>
        <p className={styles.desc}>
          수집 파이프라인이 만든 순위 CSV를 올려 새 스냅샷으로 저장합니다. UTF-8, 5MB 이하.
        </p>
      </div>

      <form onSubmit={upload} className={styles.row}>
        <input
          ref={inputRef}
          type="file"
          accept=".csv,text/csv"
          hidden
          onChange={(event) => {
            if (slug) {
              choose(slug, event.target.files?.[0]);
            }
            // 같은 파일을 고쳐서 다시 골라도 change가 불리게 비운다
            event.target.value = "";
          }}
        />
        <div className={styles.sources}>
          <button
            type="button"
            className="btn btn-secondary"
            disabled={!platform || busy !== null}
            onClick={() => inputRef.current?.click()}
          >
            파일 고르기
          </button>
          <button
            type="button"
            className="btn btn-secondary"
            disabled={!platform || busy !== null}
            onClick={fetchFromServer}
          >
            {fetching
              ? "가져오는 중"
              : platform
                ? `서버에서 최신 ${platform.label} 스냅샷 가져오기`
                : "서버에서 최신 스냅샷 가져오기"}
          </button>
        </div>
        <span className={`truncate ${styles.fileName}`}>
          {file
            ? `${serverFolder ? `${serverFolder}/` : ""}${file.name} · ${formatSize(file.size)}`
            : "고른 파일이 없습니다"}
        </span>
        <button
          type="submit"
          className="btn btn-primary"
          disabled={!file || file.size > MAX_BYTES || busy !== null}
        >
          {uploading ? "올리는 중" : "업로드"}
        </button>
      </form>

      {error && (
        <div role="alert" className={`notice notice-danger ${styles.message}`}>
          <Icon name="alert" size={18} className={styles.messageIcon} />
          <div className={styles.messageBody}>
            <p>{error.message}</p>
            <Lines
              items={error.lines.map((line) => ({
                key: `${line.field}/${line.message}`,
                text: `${line.field}: ${line.message}`,
              }))}
            />
          </div>
        </div>
      )}

      {result && (
        <div role="status" className={`notice ${styles.message}`}>
          <Icon name="check" size={18} className={styles.messageIcon} />
          <div className={styles.messageBody}>
            <p>
              <span className="num">{formatDateTime(result.collectedAt)}</span> 수집분을 저장했습니다. 순위{" "}
              <b className="num">{result.savedRankingCount}</b>개, 링크{" "}
              <b className="num">{result.savedLinkCount}</b>개.
            </p>
            {result.skipped.length > 0 && (
              <>
                <p className={styles.messageSub}>저장하지 않은 줄 {result.skipped.length}개</p>
                <Lines
                  items={result.skipped.map((row) => ({
                    key: String(row.line),
                    text: `${row.line}번째 줄 (${row.category} · ${row.keyword || "키워드 없음"}): ${row.reason}`,
                  }))}
                />
              </>
            )}
            {result.merged.length > 0 && (
              <>
                <p className={styles.messageSub}>하나로 합친 키워드 {result.merged.length}개</p>
                <Lines
                  items={result.merged.map((row) => ({
                    key: `${row.category}/${row.keyword}`,
                    text: `${row.category} · ${row.keyword}: ${row.lines.join(", ")}번째 줄`,
                  }))}
                />
              </>
            )}
          </div>
        </div>
      )}
    </section>
  );
}

// 줄별 안내 목록. 수백 줄이 틀린 파일을 올려도 카드가 끝없이 길어지지 않게 앞의 MAX_LINES개만 보이고 나머지는 개수로 알린다.
function Lines({ items }: { items: { key: string; text: string }[] }) {
  if (items.length === 0) {
    return null;
  }
  return (
    <ul className={styles.lines}>
      {items.slice(0, MAX_LINES).map((item) => (
        <li key={item.key}>{item.text}</li>
      ))}
      {items.length > MAX_LINES && <li>외 {items.length - MAX_LINES}건</li>}
    </ul>
  );
}

function formatSize(bytes: number): string {
  return bytes < 1024 * 1024 ? `${Math.max(1, Math.round(bytes / 1024))}KB` : `${(bytes / 1024 / 1024).toFixed(1)}MB`;
}

/** 2026-12-01T11:43:00 → 2026-12-01 11:43:00. 시간대 없는 시각이라 Date로 바꾸지 않고 글자만 바꾼다 */
function formatDateTime(value: string): string {
  return value.slice(0, 19).replace("T", " ");
}
