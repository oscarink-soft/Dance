// Generado por web/scripts/sync-shared.mjs desde web/src/lib/choreography: no lo edites aquí.
/*
 * Formato de lesson.json (docs/formato-leccion.md), versión 2: lo que el sitio arma y la app lee.
 * Las coreografías de la comunidad no llevan instructor (video y poses): solo pasos y canción.
 *
 * Este archivo y los demás de esta carpeta no dependen de Next.js ni de Node: se copian tal cual
 * a supabase/functions/_shared/choreography para que la Edge Function "publish" valide igual.
 */

export type FootName = "left" | "right";
export type Level = "beginner" | "intermediate" | "advanced";

/** [x, y] en centímetros: x hacia la derecha de quien baila, y hacia adelante (la pantalla). */
export type PointJson = [number, number];

export interface FloorStepJson {
  count: number;
  foot: FootName;
  /** Sin `to`, el pie no se mueve: solo recibe el peso. */
  to?: PointJson;
}

export interface FloorJson {
  start: { left: PointJson; right: PointJson };
  steps: FloorStepJson[];
}

export interface TempoChangeJson {
  fromMs: number;
  bpm: number;
}

export interface SongTimingJson {
  bpm: number;
  firstOneMs: number;
  segments?: TempoChangeJson[];
}

export interface SongJson {
  youtube: string;
  startMs?: number;
  endMs: number;
  timing: SongTimingJson;
}

export interface LessonJson {
  formatVersion: number;
  id: string;
  order?: number;
  style: string;
  level?: Level;
  title: Record<string, string>;
  description?: Record<string, string>;
  bpm: number;
  countsPerCycle?: number;
  stepCounts?: number[];
  rhythm?: { pattern: string; clave?: string };
  floor?: FloorJson;
  song?: SongJson;
}
