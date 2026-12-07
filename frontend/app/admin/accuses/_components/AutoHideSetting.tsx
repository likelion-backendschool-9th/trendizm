"use client";

import { useEffect, useId, useState } from "react";
import styles from "@/app/admin/accuses/_components/Accuses.module.css";
import { apiFetch } from "@/lib/api/client";
import { ApiError } from "@/lib/api/types";

type Setting = {
  autoHideEnabled: boolean;
  autoHideThreshold: number;
  minThreshold: number;
  maxThreshold: number;
};

// 신고 내역의 자동 숨김 설정(#210). 목록과 따로 두고, 저장은 있는 GET/PUT /api/admin/accuses/auto-hide를 부른다.
export default function AutoHideSetting() {
  const thresholdId = useId();
  const [setting, setSetting] = useState<Setting | null>(null);
  const [enabled, setEnabled] = useState(false);
  const [threshold, setThreshold] = useState("");
  const [loadError, setLoadError] = useState<string | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [notice, setNotice] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);
  const [reloadKey, setReloadKey] = useState(0);

  useEffect(() => {
    const controller = new AbortController();

    async function load(signal: AbortSignal) {
      try {
        const loaded = await apiFetch<Setting>("/api/admin/accuses/auto-hide", { signal });
        if (signal.aborted) return;
        setSetting(loaded);
        setEnabled(loaded.autoHideEnabled);
        setThreshold(String(loaded.autoHideThreshold));
        setLoadError(null);
      } catch (caught) {
        if (signal.aborted) return;
        setLoadError(caught instanceof ApiError ? caught.message : "자동 숨김 설정을 불러오지 못했어요.");
      }
    }

    // 상태는 응답이 온 뒤에만 바꾼다
    void load(controller.signal);
    return () => controller.abort();
  }, [reloadKey]);

  async function save() {
    if (!setting || saving) return;
    const next = parseThreshold(threshold, setting.minThreshold, setting.maxThreshold);
    if (next === null) {
      setNotice(null);
      setError(`기준 수는 ${setting.minThreshold}에서 ${setting.maxThreshold} 사이의 정수여야 해요.`);
      return;
    }
    setSaving(true);
    setError(null);
    setNotice(null);
    try {
      const saved = await apiFetch<Setting>("/api/admin/accuses/auto-hide", {
        method: "PUT",
        body: { enabled, threshold: next },
      });
      setSetting(saved);
      setEnabled(saved.autoHideEnabled);
      setThreshold(String(saved.autoHideThreshold));
      setNotice(
        saved.autoHideEnabled
          ? `자동 숨김을 켰어요. 기준은 ${saved.autoHideThreshold}건이에요.`
          : "자동 숨김을 껐어요.",
      );
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : "저장하지 못했어요. 잠시 후 다시 시도해 주세요.");
    } finally {
      setSaving(false);
    }
  }

  if (loadError && !setting) {
    return (
      <section className={styles.setting} aria-label="자동 숨김">
        <p role="alert" className="field-error">
          {loadError}
        </p>
        <button type="button" className="btn btn-secondary btn-sm" onClick={() => setReloadKey((key) => key + 1)}>
          다시 시도
        </button>
      </section>
    );
  }

  const hintId = `${thresholdId}-hint`;

  return (
    <section className={styles.setting} aria-label="자동 숨김">
      <div className={styles.settingMain}>
        <label className={styles.toggle}>
          <input
            type="checkbox"
            checked={enabled}
            disabled={!setting || saving}
            onChange={(event) => {
              setEnabled(event.target.checked);
              setNotice(null);
            }}
          />
          자동 숨김
        </label>
        <label className={styles.thresholdLabel} htmlFor={thresholdId}>
          기준 수
          <input
            id={thresholdId}
            className={`input ${styles.threshold}`}
            inputMode="numeric"
            autoComplete="off"
            value={threshold}
            disabled={!setting || saving}
            aria-describedby={hintId}
            onChange={(event) => {
              setThreshold(event.target.value);
              setError(null);
              setNotice(null);
            }}
          />
        </label>
        <button
          type="button"
          className="btn btn-primary btn-sm"
          disabled={!setting || saving}
          onClick={() => void save()}
        >
          {saving ? "저장 중..." : "저장"}
        </button>
      </div>
      <p id={hintId} className="field-hint">
        {setting
          ? `켜 두면 신고가 들어올 때 처리 대기 신고가 기준 수(${setting.minThreshold}~${setting.maxThreshold}) 이상인 글을 숨깁니다. 켜기 전에 기준을 넘은 글은 다음 신고 때 숨겨집니다. 댓글은 자동으로 숨기지 않습니다.`
          : "불러오는 중..."}
      </p>
      {error && (
        <p role="alert" className="field-error">
          {error}
        </p>
      )}
      <p role="status" className={styles.notice}>
        {notice}
      </p>
    </section>
  );
}

/** 앞뒤 공백·NBSP·폭 없는 문자를 지운 뒤 범위 안 정수만 받는다. 전각 숫자·NULL 문자는 거절한다 */
function parseThreshold(value: string, min: number, max: number): number | null {
  const cleaned = value.replaceAll("\u00a0", "").replaceAll("\u200b", "").replaceAll("\ufeff", "").trim();
  if (cleaned.includes("\u0000") || !/^[0-9]+$/.test(cleaned)) return null;
  const number = Number(cleaned);
  if (!Number.isInteger(number) || number < min || number > max) return null;
  return number;
}
