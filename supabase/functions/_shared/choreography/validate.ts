// Generado por web/scripts/sync-shared.mjs desde web/src/lib/choreography: no lo edites aquí.
/*
 * Validador de lecciones sin instructor (coreografías de la comunidad), con las mismas reglas que
 * LessonParser de la app. Los dos se prueban con docs/fixtures/coreografia/validacion.json.
 *
 * Devuelve la lista de problemas (vacía si la lección es válida). Cada mensaje nombra el campo,
 * como en la app ("song.timing.bpm 39.9 fuera de rango (40–240)").
 */
import { timeOfBeat } from "./timing.ts";

export const SUPPORTED_FORMAT_VERSION = 2;
export const BPM_MIN = 40;
export const BPM_MAX = 240;
export const FLOOR_LIMIT_CM = 300;
export const FLOOR_CLOSE_CM = 1;
export const SONG_MAX_MS = 3 * 60 * 60 * 1000;
export const MAX_TEMPO_CHANGES = 64;
export const YOUTUBE_ID = /^[A-Za-z0-9_-]{11}$/;

const LEVELS = ["beginner", "intermediate", "advanced"];
const RHYTHM_PATTERNS = ["salsa", "beat"];
const CLAVES = ["2-3", "3-2"];

class Invalid extends Error {}

type Json = Record<string, unknown>;

function fail(message: string): never {
  throw new Invalid(message);
}

function isObject(value: unknown): value is Json {
  return typeof value === "object" && value !== null && !Array.isArray(value);
}

function int(value: unknown, where: string, fallback?: number): number {
  if (value === undefined && fallback !== undefined) return fallback;
  if (typeof value !== "number" || !Number.isSafeInteger(value)) {
    fail(`JSON no válido: ${where} debe ser un número entero`);
  }
  return value;
}

function num(value: unknown, where: string): number {
  if (typeof value !== "number" || !Number.isFinite(value)) fail(`JSON no válido: ${where} debe ser un número`);
  return value;
}

function str(value: unknown, where: string, fallback?: string): string {
  if (value === undefined && fallback !== undefined) return fallback;
  if (typeof value !== "string") fail(`JSON no válido: ${where} debe ser texto`);
  return value;
}

function textMap(value: unknown, where: string, required: boolean): Record<string, string> {
  if (value === undefined && !required) return {};
  if (!isObject(value) || Object.values(value).some((v) => typeof v !== "string")) {
    fail(`JSON no válido: ${where} debe ser un objeto de textos por idioma`);
  }
  return value as Record<string, string>;
}

function point(value: unknown, where: string): [number, number] {
  if (!Array.isArray(value) || value.some((v) => typeof v !== "number")) {
    fail(`JSON no válido: ${where} debe ser una lista de números`);
  }
  if (value.length !== 2) fail(`${where} debe tener 2 números [x, y] en centímetros`);
  if (value.some((v) => Number.isNaN(v) || Math.abs(v) > FLOOR_LIMIT_CM)) {
    fail(`${where} está fuera de rango (±${FLOOR_LIMIT_CM} cm)`);
  }
  return [value[0], value[1]];
}

function validateFloor(value: unknown, countsPerCycle: number): void {
  if (!isObject(value) || !isObject(value.start)) fail("JSON no válido: floor debe tener start y steps");
  const start = { left: point(value.start.left, "floor.start.left"), right: point(value.start.right, "floor.start.right") };
  if (!Array.isArray(value.steps)) fail("JSON no válido: floor.steps debe ser una lista");
  if (value.steps.length === 0) fail("floor.steps necesita al menos un paso");
  const steps = value.steps.map((raw: unknown, index: number) => {
    const where = `floor.steps[${index}]`;
    if (!isObject(raw)) fail(`JSON no válido: ${where} debe ser un objeto`);
    const count = int(raw.count, `${where}.count`);
    if (count < 1 || count > countsPerCycle) fail(`${where}: count ${count} fuera de rango (1–${countsPerCycle})`);
    const footText = str(raw.foot, `${where}.foot`);
    const foot = footText.toLowerCase();
    if (foot !== "left" && foot !== "right") fail(`${where}: foot "${footText}" no es válido (left o right)`);
    const to = raw.to === undefined || raw.to === null ? null : point(raw.to, `${where}.to`);
    return { count, foot: foot as "left" | "right", to };
  });
  steps.sort((a, b) => a.count - b.count);
  for (let i = 1; i < steps.length; i++) {
    if (steps[i].count === steps[i - 1].count) fail(`floor.steps: el tiempo ${steps[i].count} tiene dos pasos`);
  }
  // El ciclo se repite: al terminar, cada pie debe estar donde empezó.
  const feet = { left: start.left, right: start.right };
  for (const step of steps) if (step.to) feet[step.foot] = step.to;
  for (const foot of ["left", "right"] as const) {
    const [x, y] = feet[foot];
    const [sx, sy] = start[foot];
    if (Math.hypot(x - sx, y - sy) > FLOOR_CLOSE_CM) {
      fail(
        `floor: al terminar la cuenta el pie ${foot} queda en [${Math.round(x)}, ${Math.round(y)}] y empezó en ` +
          `[${Math.round(sx)}, ${Math.round(sy)}]; debe volver a su lugar para que el paso se repita`,
      );
    }
  }
}

function checkSongBpm(value: unknown, where: string): number {
  const bpm = num(value, where);
  if (bpm < BPM_MIN || bpm > BPM_MAX) fail(`${where} ${bpm} fuera de rango (${BPM_MIN}–${BPM_MAX})`);
  return bpm;
}

function validateSong(value: unknown, lessonBpm: number, countsPerCycle: number): void {
  if (!isObject(value)) fail("JSON no válido: song debe ser un objeto");
  const youtube = str(value.youtube, "song.youtube");
  if (!YOUTUBE_ID.test(youtube)) fail(`song.youtube "${youtube}" no es un id de video de YouTube (11 caracteres)`);
  const startMs = int(value.startMs, "song.startMs", 0);
  const endMs = int(value.endMs, "song.endMs");
  if (startMs < 0) fail("song.startMs no puede ser negativo");
  if (endMs <= startMs) fail("song.endMs debe ser mayor que song.startMs");
  if (endMs > SONG_MAX_MS) fail(`song.endMs pasa de ${SONG_MAX_MS / 3_600_000} horas`);
  if (!isObject(value.timing)) fail("JSON no válido: song.timing es obligatorio");
  const timing = value.timing;
  const bpm = checkSongBpm(timing.bpm, "song.timing.bpm");
  const firstOneMs = int(timing.firstOneMs, "song.timing.firstOneMs");
  if (firstOneMs < startMs || firstOneMs >= endMs) {
    fail("song.timing.firstOneMs debe caer dentro del tramo (song.startMs–song.endMs)");
  }
  const rawSegments = timing.segments ?? [];
  if (!Array.isArray(rawSegments)) fail("JSON no válido: song.timing.segments debe ser una lista");
  if (rawSegments.length > MAX_TEMPO_CHANGES) fail(`song.timing.segments admite hasta ${MAX_TEMPO_CHANGES} cambios`);
  let previous = firstOneMs;
  const segments = rawSegments.map((raw: unknown, index: number) => {
    const where = `song.timing.segments[${index}]`;
    if (!isObject(raw)) fail(`JSON no válido: ${where} debe ser un objeto`);
    const fromMs = int(raw.fromMs, `${where}.fromMs`);
    if (fromMs <= previous) fail(`${where}.fromMs debe ir después del primer 1 y del cambio anterior`);
    if (fromMs >= endMs) fail(`${where}.fromMs debe caer antes de song.endMs`);
    const segmentBpm = checkSongBpm(raw.bpm, `${where}.bpm`);
    previous = fromMs;
    return { fromMs, bpm: segmentBpm };
  });
  if (Math.abs(lessonBpm - bpm) >= 1) fail(`bpm ${lessonBpm} debe ser song.timing.bpm redondeado (${bpm})`);
  // Al menos una vuelta completa de la cuenta entre el primer 1 y el final del tramo.
  if (timeOfBeat({ bpm, firstOneMs, segments }, countsPerCycle) > endMs) {
    fail(`song.endMs: el tramo debe durar al menos una vuelta de la cuenta (${countsPerCycle} tiempos) después del primer 1`);
  }
}

function validateOrThrow(lesson: unknown): void {
  if (!isObject(lesson)) fail("JSON no válido: la lección debe ser un objeto");
  const version = int(lesson.formatVersion, "formatVersion");
  if (version < 1 || version > SUPPORTED_FORMAT_VERSION) {
    fail(`formatVersion ${version} no es compatible (esta versión de la app lee hasta ${SUPPORTED_FORMAT_VERSION})`);
  }
  const id = str(lesson.id, "id");
  if (lesson.order !== undefined) int(lesson.order, "order");
  str(lesson.style, "style");
  const level = str(lesson.level, "level", "beginner");
  const title = textMap(lesson.title, "title", true);
  textMap(lesson.description, "description", false);
  const bpm = int(lesson.bpm, "bpm");
  const countsPerCycle = int(lesson.countsPerCycle, "countsPerCycle", 8);
  const stepCountsRaw = lesson.stepCounts ?? [1, 2, 3, 5, 6, 7];
  if (!Array.isArray(stepCountsRaw)) fail("JSON no válido: stepCounts debe ser una lista");
  const stepCounts = stepCountsRaw.map((value: unknown, i: number) => int(value, `stepCounts[${i}]`));
  if (lesson.firstCountMs !== undefined) int(lesson.firstCountMs, "firstCountMs");

  if (id.trim() === "") fail("id está vacío");
  if (Object.keys(title).length === 0) fail("title necesita al menos un idioma");
  if (bpm < BPM_MIN || bpm > BPM_MAX) fail(`bpm ${bpm} fuera de rango (${BPM_MIN}–${BPM_MAX})`);
  if (countsPerCycle < 1 || countsPerCycle > 16) fail("countsPerCycle debe estar entre 1 y 16");
  if (stepCounts.some((c) => c < 1 || c > countsPerCycle)) fail(`stepCounts solo puede contener tiempos entre 1 y ${countsPerCycle}`);
  if (!LEVELS.includes(level.toLowerCase())) fail(`level "${level}" no es válido (beginner, intermediate o advanced)`);

  // El sitio solo arma lecciones sin instructor: video y frames no deben venir.
  const hasVideo = lesson.video !== undefined && lesson.video !== null;
  const frames = lesson.frames ?? [];
  if (!Array.isArray(frames)) fail("JSON no válido: frames debe ser una lista");
  if (!hasVideo && frames.length > 0) fail("frames: sin video no puede haber cuadros; agrega video o quita frames");
  if (hasVideo) fail("video: las coreografías de la comunidad no llevan video del instructor");
  if (version < 2) fail("video: obligatorio en formatVersion 1; una lección de solo pasos usa formatVersion 2");
  if (lesson.floor === undefined || lesson.floor === null) {
    fail("floor: obligatorio en una lección sin instructor (video y frames); es lo único que se practica");
  }
  validateFloor(lesson.floor, countsPerCycle);
  if (lesson.rhythm !== undefined && lesson.rhythm !== null) {
    if (!isObject(lesson.rhythm)) fail("JSON no válido: rhythm debe ser un objeto");
    const pattern = str(lesson.rhythm.pattern, "rhythm.pattern");
    if (!RHYTHM_PATTERNS.includes(pattern)) fail(`rhythm.pattern "${pattern}" no existe; usa "salsa" o "beat"`);
    const clave = str(lesson.rhythm.clave, "rhythm.clave", "2-3");
    if (!CLAVES.includes(clave)) fail(`rhythm.clave debe ser "2-3" o "3-2" (es "${clave}")`);
  }
  if (lesson.song !== undefined && lesson.song !== null) validateSong(lesson.song, bpm, countsPerCycle);
}

/** Problemas de [lesson]; lista vacía si es válida. Se detiene en el primero, como la app. */
export function validateLesson(lesson: unknown): string[] {
  try {
    validateOrThrow(lesson);
    return [];
  } catch (error) {
    if (error instanceof Invalid) return [error.message];
    throw error;
  }
}
