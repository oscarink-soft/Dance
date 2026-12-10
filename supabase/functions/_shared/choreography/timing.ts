// Generado por web/scripts/sync-shared.mjs desde web/src/lib/choreography: no lo edites aquí.
/*
 * El tiempo marcado sobre una canción. Misma cuenta que SongTiming de la app; las dos se prueban
 * con docs/fixtures/coreografia/tiempos.json.
 */
import type { SongTimingJson } from "./types.ts";

const MS_PER_MINUTE = 60_000;
/** Evita que un redondeo deje el instante exacto de un tiempo en el anterior. */
const EDGE_BEATS = 1e-6;

/** Tiempos transcurridos desde el primer "1" en [songMs]; negativo antes de él. */
export function beatAt(timing: SongTimingJson, songMs: number): number {
  let beat = 0;
  let fromMs = timing.firstOneMs;
  let bpm = timing.bpm;
  for (const change of timing.segments ?? []) {
    if (songMs < change.fromMs) break;
    beat += ((change.fromMs - fromMs) * bpm) / MS_PER_MINUTE;
    fromMs = change.fromMs;
    bpm = change.bpm;
  }
  return beat + ((songMs - fromMs) * bpm) / MS_PER_MINUTE;
}

/** Instante de la canción (ms) en el que cae el tiempo [beat]. Inverso de [beatAt]. */
export function timeOfBeat(timing: SongTimingJson, beat: number): number {
  let startBeat = 0;
  let fromMs = timing.firstOneMs;
  let bpm = timing.bpm;
  for (const change of timing.segments ?? []) {
    const changeBeat = startBeat + ((change.fromMs - fromMs) * bpm) / MS_PER_MINUTE;
    if (beat < changeBeat) break;
    startBeat = changeBeat;
    fromMs = change.fromMs;
    bpm = change.bpm;
  }
  return fromMs + ((beat - startBeat) * MS_PER_MINUTE) / bpm;
}

/** Número de la cuenta (1..[countsPerCycle]) que suena en [songMs]; antes del primer "1", el 8. */
export function countAt(timing: SongTimingJson, songMs: number, countsPerCycle: number): number {
  const beat = Math.floor(beatAt(timing, songMs) + EDGE_BEATS);
  return (((beat % countsPerCycle) + countsPerCycle) % countsPerCycle) + 1;
}

/** Tempo que suena en [songMs]. */
export function bpmAt(timing: SongTimingJson, songMs: number): number {
  let bpm = timing.bpm;
  for (const change of timing.segments ?? []) {
    if (songMs >= change.fromMs) bpm = change.bpm;
  }
  return bpm;
}
