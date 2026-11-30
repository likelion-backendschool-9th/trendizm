"use client";

import { useState } from "react";
import styles from "@/app/signup/_components/ChoiceGroup.module.css";

type ChoiceGroupProps = {
  name: string;
  legend: string;
  options: string[];
  // true면 여러 개, false면 하나만 고른다.
  multiple: boolean;
};

// 선택지 묶음(네모 선택지 버튼 .b-opt). 선택 상태를 직접 들고 있는다.
// 실제 값은 숨긴 radio/checkbox가 들고 있어서 form으로 그대로 전송된다.
// 고른 선택지는 그 입력이 checked일 때 공용 CSS(.b-opt:has(input:checked))가 보라색으로 칠한다.
export default function ChoiceGroup({
  name,
  legend,
  options,
  multiple,
}: ChoiceGroupProps) {
  const [selected, setSelected] = useState<string[]>([]);

  function toggle(option: string) {
    setSelected((current) => {
      if (!multiple) {
        return [option];
      }
      return current.includes(option)
        ? current.filter((value) => value !== option)
        : [...current, option];
    });
  }

  return (
    <fieldset>
      <legend className="b-lab">
        {legend} <span className="b-mut b-fw-normal">· {multiple ? "여러 개 선택" : "하나 선택"}</span>
      </legend>
      <div className={`b-optg ${styles.options}`}>
        {options.map((option) => {
          const checked = selected.includes(option);

          return (
            <label key={option} className={`b-opt ${styles.option}`}>
              <input
                type={multiple ? "checkbox" : "radio"}
                name={name}
                value={option}
                checked={checked}
                onChange={() => toggle(option)}
                // 선택지 모양으로만 보여 주고 입력 요소는 숨긴다.
                className={styles.input}
              />
              {option}
            </label>
          );
        })}
      </div>
    </fieldset>
  );
}
