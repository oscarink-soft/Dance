// Generado por web/scripts/sync-shared.mjs desde web/src/lib/choreography: no lo edites aquí.
/*
 * El borrador del editor: lo que se guarda mientras la persona trabaja (en el navegador o en
 * choreographies.draft) y cómo se convierte en un lesson.json v2 para validar y publicar.
 * Puede estar a medias; solo la lección que sale de draftToLesson tiene que ser válida.
 */
import { template, cloneFloor } from "./templates.ts";
import type { FloorJson, LessonJson, Level, SongTimingJson } from "./types.ts";

export interface DraftSong {
  youtube: string;
  /** Título del video, solo para mostrarlo mientras se edita. */
  title?: string;
  startMs: number;
  endMs: number | null;
  timing: SongTimingJson | null;
}

export interface Draft {
  title: string;
  description: string;
  style: string;
  level: Level;
  song: DraftSong | null;
  countsPerCycle: number;
  floor: FloorJson;
}

export const STYLES: { id: string; name: string }[] = [
  { id: "salsa", name: "Salsa" },
  { id: "bachata", name: "Bachata" },
  { id: "cumbia", name: "Cumbia" },
  { id: "merengue", name: "Merengue" },
  { id: "otro", name: "Otro" },
];

export const LEVELS: { id: Level; name: string }[] = [
  { id: "beginner", name: "Principiante" },
  { id: "intermediate", name: "Intermedio" },
  { id: "advanced", name: "Avanzado" },
];

export const TITLE_MIN = 3;
export const TITLE_MAX = 80;
export const DESCRIPTION_MAX = 1000;

export function emptyDraft(): Draft {
  return {
    title: "",
    description: "",
    style: "salsa",
    level: "beginner",
    song: null,
    countsPerCycle: 8,
    floor: cloneFloor(template("basico").floor),
  };
}

/** Tiempos de la cuenta en los que hay paso, en orden. */
export function stepCounts(floor: FloorJson): number[] {
  return [...new Set(floor.steps.map((s) => s.count))].sort((a, b) => a - b);
}

/**
 * Lección v2 que describe el borrador. [id] es el de la coreografía publicada ("c-" + short_id);
 * mientras se edita, "c-borrador". Lo que falta (sin canción, sin tiempo) queda fuera y el
 * validador lo señala.
 */
export function draftToLesson(draft: Draft, id = "c-borrador"): LessonJson {
  const title = draft.title.trim();
  const description = draft.description.trim();
  const lesson: LessonJson = {
    formatVersion: 2,
    id,
    style: draft.style,
    level: draft.level,
    title: { es: title },
    ...(description ? { description: { es: description } } : {}),
    bpm: draft.song?.timing ? Math.round(draft.song.timing.bpm) : 0,
    countsPerCycle: draft.countsPerCycle,
    stepCounts: stepCounts(draft.floor),
    floor: cloneFloor(draft.floor),
  };
  const song = draft.song;
  if (song?.timing && song.endMs !== null) {
    const segments = song.timing.segments ?? [];
    lesson.song = {
      youtube: song.youtube,
      startMs: song.startMs,
      endMs: song.endMs,
      timing: {
        bpm: song.timing.bpm,
        firstOneMs: song.timing.firstOneMs,
        ...(segments.length > 0 ? { segments: segments.map((s) => ({ fromMs: s.fromMs, bpm: s.bpm })) } : {}),
      },
    };
  }
  return lesson;
}

/**
 * Lo que falta para publicar, en el orden de los pasos del editor. El validador de la lección
 * revisa el resto; esto agrega lo que el formato permite pero la comunidad no (título corto,
 * sin canción).
 */
export function draftProblems(draft: Draft): { step: "song" | "timing" | "steps" | "publish"; text: string }[] {
  const problems: { step: "song" | "timing" | "steps" | "publish"; text: string }[] = [];
  if (!draft.song) problems.push({ step: "song", text: "Elige la canción de YouTube." });
  else if (!draft.song.timing) problems.push({ step: "timing", text: "Marca el tiempo: toca en cada 1 de la canción." });
  else if (draft.song.endMs === null) problems.push({ step: "timing", text: "Marca dónde termina el tramo que se baila." });
  const title = draft.title.trim();
  if (title.length < TITLE_MIN || title.length > TITLE_MAX) {
    problems.push({ step: "publish", text: `El título debe tener entre ${TITLE_MIN} y ${TITLE_MAX} caracteres.` });
  }
  if (draft.description.length > DESCRIPTION_MAX) {
    problems.push({ step: "publish", text: `La descripción admite hasta ${DESCRIPTION_MAX} caracteres.` });
  }
  return problems;
}

/** Lee un borrador guardado; lo que no se entiende vuelve al valor por defecto. */
export function parseDraft(value: unknown): Draft {
  const base = emptyDraft();
  if (typeof value !== "object" || value === null) return base;
  const v = value as Partial<Draft>;
  return {
    title: typeof v.title === "string" ? v.title : base.title,
    description: typeof v.description === "string" ? v.description : base.description,
    style: typeof v.style === "string" && /^[a-z]{2,20}$/.test(v.style) ? v.style : base.style,
    level: LEVELS.some((l) => l.id === v.level) ? (v.level as Level) : base.level,
    song: isDraftSong(v.song) ? v.song : null,
    countsPerCycle: typeof v.countsPerCycle === "number" && v.countsPerCycle >= 1 && v.countsPerCycle <= 16 ? v.countsPerCycle : 8,
    floor: isFloor(v.floor) ? v.floor : base.floor,
  };
}

function isDraftSong(value: unknown): value is DraftSong {
  if (typeof value !== "object" || value === null) return false;
  const s = value as DraftSong;
  return typeof s.youtube === "string" && typeof s.startMs === "number" && (s.endMs === null || typeof s.endMs === "number");
}

function isFloor(value: unknown): value is FloorJson {
  if (typeof value !== "object" || value === null) return false;
  const f = value as FloorJson;
  return typeof f.start === "object" && Array.isArray(f.steps) && f.steps.length > 0;
}
