"use client";

import { useSyncExternalStore } from "react";
import { Icon } from "./Icon";

export type Theme = "light" | "dark";
export const THEME_KEY = "dance.tema";

/** Script que pone el tema guardado antes de pintar (evita el destello del tema claro). */
export const THEME_SCRIPT = `try{if(localStorage.getItem("${THEME_KEY}")==="dark")document.documentElement.dataset.theme="dark"}catch(e){}`;

const listeners = new Set<() => void>();

function currentTheme(): Theme {
  return document.documentElement.dataset.theme === "dark" ? "dark" : "light";
}

function setTheme(theme: Theme) {
  if (theme === "dark") document.documentElement.dataset.theme = "dark";
  else delete document.documentElement.dataset.theme;
  try {
    localStorage.setItem(THEME_KEY, theme);
  } catch {
    // Sin almacenamiento (modo privado): el tema dura lo que la página.
  }
  listeners.forEach((l) => l());
}

export function ThemeToggle() {
  const theme = useSyncExternalStore(
    (listener) => {
      listeners.add(listener);
      return () => listeners.delete(listener);
    },
    currentTheme,
    () => "light" as Theme,
  );
  return (
    <div className="segmented" role="group" aria-label="Tema">
      <button type="button" aria-pressed={theme === "light"} onClick={() => setTheme("light")}>
        <Icon name="sun" />
        Claro
      </button>
      <button type="button" aria-pressed={theme === "dark"} onClick={() => setTheme("dark")}>
        <Icon name="moon" />
        Oscuro
      </button>
    </div>
  );
}
