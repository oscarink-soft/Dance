// Generado por web/scripts/sync-shared.mjs desde web/src/lib/choreography: no lo edites aquí.
/*
 * Cambios del editor de pasos. Cada función devuelve un plan nuevo (no cambia el que recibe), con
 * los pasos ordenados por tiempo.
 */
import { distance, endOfCycle, FEET, SAME_PLACE_CM } from "./floor.ts";
import type { FloorJson, FloorStepJson, FootName, PointJson } from "./types.ts";
import { FLOOR_CLOSE_CM, FLOOR_LIMIT_CM } from "./validate.ts";

/** Las posiciones se ajustan a 5 cm: la cuadrícula de 20 cm se parte en cuatro. */
export const SNAP_CM = 5;
/**
 * Cerca de su lugar de salida o de donde ya estaba, el pie cae justo ahí aunque no sea múltiplo de
 * 5 cm (las lecciones arrancan con los pies a ±8 cm); si no, nunca podría volver a su lugar.
 */
export const MAGNET_CM = SNAP_CM / 2;

export function snapPoint(point: PointJson, snap = SNAP_CM): PointJson {
  const fit = (v: number) => {
    const snapped = Math.round(v / snap) * snap;
    return Math.max(-FLOOR_LIMIT_CM, Math.min(FLOOR_LIMIT_CM, snapped)) + 0; // + 0 quita el −0
  };
  return [fit(point[0]), fit(point[1])];
}

function attract(point: PointJson, anchors: PointJson[]): PointJson {
  const snapped = snapPoint(point);
  const anchor = anchors.find((a) => distance(point, a) < MAGNET_CM || distance(snapped, a) < MAGNET_CM);
  return anchor ? [anchor[0], anchor[1]] : snapped;
}

function sorted(steps: FloorStepJson[]): FloorStepJson[] {
  return [...steps].sort((a, b) => a.count - b.count);
}

/** Dónde está [foot] justo antes del tiempo [count]. */
export function footBefore(floor: FloorJson, count: number, foot: FootName): PointJson {
  let at = floor.start[foot];
  for (const step of sorted(floor.steps)) {
    if (step.count >= count) break;
    if (step.foot === foot && step.to) at = step.to;
  }
  return at;
}

/** Qué pie pisa en [count]: null quita el paso de ese tiempo. Un pie nuevo empieza sin moverse. */
export function setFoot(floor: FloorJson, count: number, foot: FootName | null): FloorJson {
  const others = floor.steps.filter((s) => s.count !== count);
  if (foot === null) return { start: floor.start, steps: sorted(others) };
  const current = floor.steps.find((s) => s.count === count);
  if (current && current.foot === foot) return floor;
  return { start: floor.start, steps: sorted([...others, { count, foot }]) };
}

/**
 * A dónde va el pie del tiempo [count] (ajustado a 5 cm). Si queda donde ya estaba, el paso pasa
 * a ser solo un cambio de peso.
 */
export function setTarget(floor: FloorJson, count: number, to: PointJson | null): FloorJson {
  const step = floor.steps.find((s) => s.count === count);
  if (!step) return floor;
  const others = floor.steps.filter((s) => s.count !== count);
  const before = footBefore(floor, count, step.foot);
  const target = to === null ? null : attract(to, [before, floor.start[step.foot]]);
  const stays = target === null || distance(target, before) < SAME_PLACE_CM;
  const updated: FloorStepJson = stays ? { count, foot: step.foot } : { count, foot: step.foot, to: target };
  return { start: floor.start, steps: sorted([...others, updated]) };
}

/** Mueve el destino del paso [count] una cuadrícula de [SNAP_CM] (con las flechas del teclado). */
export function nudgeTarget(floor: FloorJson, count: number, dx: number, dy: number): FloorJson {
  const step = floor.steps.find((s) => s.count === count);
  if (!step) return floor;
  const from = step.to ?? footBefore(floor, count, step.foot);
  return setTarget(floor, count, [from[0] + dx * SNAP_CM, from[1] + dy * SNAP_CM]);
}

/** Pies que no vuelven a su lugar al terminar la cuenta (el paso no se podría repetir). */
export function openFeet(floor: FloorJson): { foot: FootName; end: PointJson; start: PointJson }[] {
  const end = endOfCycle(floor);
  return FEET.filter((foot) => distance(end[foot], floor.start[foot]) > FLOOR_CLOSE_CM).map((foot) => ({
    foot,
    end: end[foot],
    start: floor.start[foot],
  }));
}

/** Arreglo rápido: el último paso de cada pie que quedó fuera lo devuelve a su lugar. */
export function closeCycle(floor: FloorJson): FloorJson {
  let result = floor;
  for (const { foot } of openFeet(floor)) {
    const last = sorted(result.steps).filter((s) => s.foot === foot).pop();
    if (last) result = setTarget(result, last.count, floor.start[foot]);
  }
  return result;
}
