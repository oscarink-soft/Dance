// Generado por web/scripts/sync-shared.mjs desde web/src/lib/choreography: no lo edites aquí.
/*
 * Marcar el tiempo de una canción tocando en cada "1" (o en cada tiempo). Ajusta una recta a los
 * toques: el tempo sale de la pendiente y el primer 1 de la recta, no de un toque suelto. Descarta
 * los toques que se apartan mucho, con la misma regla que "Sincronizar el sonido" de la app.
 */
import { BPM_MAX, BPM_MIN } from "./validate.ts";

export const MIN_TAPS = 4;
/** Más dispersión que esto (ms) y hay que repetir: los toques no fueron parejos. */
export const MAX_SPREAD_MS = 60;
const MIN_OUTLIER_MS = 40;
const MAD_TO_SD = 1.4826;

export type TapFit =
  | {
      kind: "fit";
      bpm: number;
      /** Dónde cae, según la recta, el primer toque que se usó: el primer 1. */
      firstOneMs: number;
      /** Dispersión de los toques respecto de la recta (ms). */
      spreadMs: number;
      used: number;
      discarded: number;
    }
  | { kind: "few"; used: number }
  | { kind: "uneven"; spreadMs: number; used: number }
  | { kind: "outOfRange"; bpm: number };

/**
 * [tapsMs]: instantes de la canción (ms) en que la persona tocó. [beatsPerTap]: tiempos entre
 * toques (8 si toca cada 1 de una cuenta de 8; 1 si toca cada tiempo).
 */
export function fitTaps(tapsMs: number[], beatsPerTap: number): TapFit {
  const taps = [...tapsMs].sort((a, b) => a - b);
  if (taps.length < MIN_TAPS) return { kind: "few", used: taps.length };

  // Periodo aproximado: la mediana de los intervalos sin los toques dobles.
  const gaps = taps.slice(1).map((t, i) => t - taps[i]);
  const period = median(gaps.filter((g) => g > median(gaps) / 2));

  // Número de vuelta de cada toque: tolera un 1 que faltó (un salto de dos periodos).
  let index = 0;
  const points: { k: number; t: number }[] = [{ k: 0, t: taps[0] }];
  for (let i = 1; i < taps.length; i++) {
    const step = Math.round((taps[i] - taps[i - 1]) / period);
    if (step === 0) continue; // toque doble: cuenta el primero
    index += step;
    points.push({ k: index, t: taps[i] });
  }
  if (points.length < MIN_TAPS) return { kind: "few", used: points.length };

  let line = fitLine(points);
  const residuals = points.map((p) => p.t - (line.a + line.b * p.k));
  const center = median(residuals);
  const mad = median(residuals.map((r) => Math.abs(r - center))) * MAD_TO_SD;
  const limit = Math.max(3 * mad, MIN_OUTLIER_MS);
  const kept = points.filter((_, i) => Math.abs(residuals[i] - center) <= limit);
  if (kept.length < MIN_TAPS) return { kind: "few", used: kept.length };
  line = fitLine(kept);

  const spread = Math.sqrt(kept.reduce((sum, p) => sum + (p.t - (line.a + line.b * p.k)) ** 2, 0) / kept.length);
  const bpm = Math.round(((60_000 * beatsPerTap) / line.b) * 100) / 100;
  if (!(bpm >= BPM_MIN && bpm <= BPM_MAX)) return { kind: "outOfRange", bpm };
  if (spread > MAX_SPREAD_MS) return { kind: "uneven", spreadMs: Math.round(spread), used: kept.length };
  return {
    kind: "fit",
    bpm,
    firstOneMs: Math.round(line.a + line.b * kept[0].k),
    spreadMs: Math.round(spread),
    used: kept.length,
    discarded: taps.length - kept.length,
  };
}

/** Mínimos cuadrados t = a + b·k. */
function fitLine(points: { k: number; t: number }[]): { a: number; b: number } {
  const n = points.length;
  const meanK = points.reduce((s, p) => s + p.k, 0) / n;
  const meanT = points.reduce((s, p) => s + p.t, 0) / n;
  let num = 0;
  let den = 0;
  for (const p of points) {
    num += (p.k - meanK) * (p.t - meanT);
    den += (p.k - meanK) ** 2;
  }
  const b = num / den;
  return { a: meanT - b * meanK, b };
}

function median(values: number[]): number {
  const sorted = [...values].sort((a, b) => a - b);
  const middle = Math.floor(sorted.length / 2);
  return sorted.length % 2 === 1 ? sorted[middle] : (sorted[middle - 1] + sorted[middle]) / 2;
}
