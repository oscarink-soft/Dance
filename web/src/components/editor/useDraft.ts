"use client";

import { useCallback, useEffect, useRef, useState } from "react";
import { emptyDraft, parseDraft, type Draft } from "@/lib/choreography/draft";

export const DRAFT_KEY = "dance.borrador";
const SAVE_DELAY_MS = 400;

export type SaveState = "idle" | "saving" | "saved" | "unavailable";

/**
 * El borrador vive en el navegador (localStorage) mientras no hay cuenta: se lee al abrir y se
 * guarda poco después de cada cambio.
 */
export function useDraft() {
  const [draft, setDraftState] = useState<Draft | null>(null);
  const [saveState, setSaveState] = useState<SaveState>("idle");
  const timer = useRef<ReturnType<typeof setTimeout> | null>(null);

  useEffect(() => {
    let stored: unknown = null;
    try {
      const text = localStorage.getItem(DRAFT_KEY);
      stored = text ? JSON.parse(text) : null;
    } catch {
      stored = null;
    }
    // Leer el navegador solo se puede después de montar (en el servidor no hay localStorage).
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setDraftState(stored ? parseDraft(stored) : emptyDraft());
    if (stored) setSaveState("saved");
  }, []);

  const save = useCallback((next: Draft) => {
    if (timer.current) clearTimeout(timer.current);
    setSaveState("saving");
    timer.current = setTimeout(() => {
      try {
        localStorage.setItem(DRAFT_KEY, JSON.stringify(next));
        setSaveState("saved");
      } catch {
        setSaveState("unavailable");
      }
    }, SAVE_DELAY_MS);
  }, []);

  const setDraft = useCallback(
    (update: (current: Draft) => Draft) => {
      setDraftState((current) => {
        if (!current) return current;
        const next = update(current);
        if (next !== current) save(next);
        return next;
      });
    },
    [save],
  );

  const reset = useCallback(() => {
    const next = emptyDraft();
    setDraftState(next);
    save(next);
  }, [save]);

  useEffect(() => () => {
    if (timer.current) clearTimeout(timer.current);
  }, []);

  return { draft, setDraft, reset, saveState };
}
