"use client";

import { useState } from "react";
import { formatMs, parseTime } from "@/lib/format/time";

interface Props {
  id: string;
  value: number | null;
  onChange: (ms: number) => void;
  label: string;
}

/** Campo de tiempo "m:ss.mmm": se edita como texto y se aplica al salir o con Enter. */
export function TimeField({ id, value, onChange, label }: Props) {
  const [text, setText] = useState<string | null>(null);
  const shown = text ?? (value === null ? "" : formatMs(value));
  const commit = () => {
    if (text === null) return;
    const parsed = parseTime(text);
    if (parsed !== null) onChange(parsed);
    setText(null);
  };
  return (
    <input
      id={id}
      className="input input-time"
      inputMode="decimal"
      aria-label={label}
      value={shown}
      placeholder="0:00.000"
      onChange={(e) => setText(e.target.value)}
      onBlur={commit}
      onKeyDown={(e) => {
        if (e.key === "Enter") commit();
        if (e.key === "Escape") setText(null);
      }}
    />
  );
}
