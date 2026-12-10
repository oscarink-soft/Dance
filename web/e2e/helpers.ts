import type { Page } from "@playwright/test";

export const SONG_ID = "Ab3_x-9KLm0";
export const BPM = 180.4;
export const FIRST_ONE_MS = 12_340;

/** Reloj de la página detenido: el tiempo solo avanza con runFor (toques exactos). */
export async function pausedClock(page: Page) {
  await page.clock.install({ time: new Date("2026-12-10T12:00:00Z") });
  await page.clock.pauseAt(new Date("2026-12-10T12:00:00Z"));
}

/** Carga la canción de prueba en el paso 1. */
export async function loadSong(page: Page, link = `https://youtu.be/${SONG_ID}`) {
  await page.getByLabel("Enlace de YouTube").fill(link);
  await page.getByRole("button", { name: "Cargar" }).click();
}

/**
 * Toca la barra espaciadora en cada 1 de la canción (con el reproductor ya sonando desde 0),
 * con un pequeño error por toque como haría una persona.
 */
export async function tapOnes(page: Page, taps: number, wobble = [8, -6, 11, -9, 4, -7, 6, -3, 5, -4, 7, -5]): Promise<number[]> {
  const period = (60_000 * 8) / BPM;
  let now = 0;
  const times: number[] = [];
  for (let i = 0; i < taps; i++) {
    const target = Math.round(FIRST_ONE_MS + i * period + wobble[i % wobble.length]);
    await page.clock.runFor(target - now);
    now = target;
    times.push(target);
    await page.keyboard.press("Space");
  }
  return times;
}

/** Un borrador completo guardado en el navegador antes de abrir la página. */
export function savedDraft(overrides: Record<string, unknown> = {}) {
  return {
    title: "",
    description: "",
    style: "salsa",
    level: "beginner",
    countsPerCycle: 8,
    song: {
      youtube: SONG_ID,
      startMs: 9_680,
      endMs: 214_000,
      timing: { bpm: BPM, firstOneMs: FIRST_ONE_MS, segments: [{ fromMs: 60_220, bpm: 182 }] },
    },
    floor: {
      start: { left: [-8, 0], right: [8, 0] },
      steps: [
        { count: 1, foot: "left", to: [-8, 16] },
        { count: 2, foot: "right" },
        { count: 3, foot: "left", to: [-8, 0] },
        { count: 5, foot: "right", to: [8, -16] },
        { count: 6, foot: "left" },
        { count: 7, foot: "right", to: [8, 0] },
      ],
    },
    ...overrides,
  };
}

export async function withDraft(page: Page, draft: object, theme: "light" | "dark" = "light") {
  await page.addInitScript(
    ([value, mode]) => {
      localStorage.setItem("dance.borrador", value as string);
      localStorage.setItem("dance.tema", mode as string);
    },
    [JSON.stringify(draft), theme],
  );
}
