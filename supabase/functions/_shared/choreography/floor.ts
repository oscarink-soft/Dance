// Generado por web/scripts/sync-shared.mjs desde web/src/lib/choreography: no lo edites aquí.
/*
 * Los pasos vistos desde arriba: recorrer el plan en el tiempo, la cuadrícula del piso y los pasos
 * en palabras. Port de Footwork, FloorGrid y FloorSteps de la app: mismo comportamiento.
 */
import type { FloorJson, FootName, PointJson } from "./types.ts";

export type Feet = Record<FootName, PointJson>;

export interface FootworkState {
  /** Posición de cada pie; el que va en el aire, a mitad de camino. */
  feet: Feet;
  /** Pie que lleva el peso. */
  weight: FootName;
  /** Tiempo de la cuenta en curso (1..N). */
  count: number;
  /** Pie que viaja durante este tiempo, o null. */
  moving: FootName | null;
  /** Siguiente paso después del tiempo en curso. */
  upcoming: { count: number; foot: FootName };
  /** Dónde cae [upcoming]. */
  upcomingAt: PointJson;
}

/** Una huella del mapa: dónde pisa un pie y en qué tiempos ("3·6"). */
export interface FloorMark {
  foot: FootName;
  at: PointJson;
  counts: number[];
}

export type StepKind = "weight" | "home" | "move";

/** Un paso dicho con palabras. forward: 1 adelante, −1 atrás. side: 1 a la derecha, −1 a la izquierda. */
export interface StepSummary {
  count: number;
  foot: FootName;
  kind: StepKind;
  forward: number;
  side: number;
}

export const SAME_PLACE_CM = 1;
export const DIRECTION_CM = 4;
export const FOOT_HALF_LENGTH_CM = 13;
export const FOOT_HALF_WIDTH_CM = 5;

export const FEET: FootName[] = ["left", "right"];

export function distance(a: PointJson, b: PointJson): number {
  return Math.hypot(a[0] - b[0], a[1] - b[1]);
}

function lerp(a: PointJson, b: PointJson, t: number): PointJson {
  return [a[0] + (b[0] - a[0]) * t, a[1] + (b[1] - a[1]) * t];
}

function smoothstep(t: number): number {
  return t * t * (3 - 2 * t);
}

function direction(delta: number): number {
  return Math.abs(delta) >= DIRECTION_CM ? Math.sign(delta) : 0;
}

/**
 * Recorre un plan de pasos en el tiempo. Como en la app, el pie viaja durante el tiempo anterior
 * al suyo y cae justo en su número: el paso del 1 se ve mientras suena el 8.
 */
export class Footwork {
  readonly counts: number;
  readonly plan: FloorJson;
  private readonly stepByCount: ({ count: number; foot: FootName; to?: PointJson } | undefined)[];
  /** Posición de los pies al caer cada tiempo (índice = tiempo − 1). */
  private readonly landed: Feet[];
  private readonly weightAt: FootName[];
  readonly marks: FloorMark[];
  readonly bounds: { minX: number; maxX: number; minY: number; maxY: number };
  readonly summaries: StepSummary[];

  constructor(plan: FloorJson, countsPerCycle: number) {
    if (plan.steps.length === 0) throw new Error("un plan de pasos necesita al menos un paso");
    this.plan = plan;
    this.counts = countsPerCycle;
    const steps = [...plan.steps].sort((a, b) => a.count - b.count);
    this.stepByCount = Array.from({ length: countsPerCycle }, () => undefined);
    for (const step of steps) this.stepByCount[step.count - 1] = step;

    let feet: Feet = { left: plan.start.left, right: plan.start.right };
    let weight: FootName = steps[steps.length - 1].foot;
    this.landed = [];
    this.weightAt = [];
    for (let index = 0; index < countsPerCycle; index++) {
      const step = this.stepByCount[index];
      if (step) {
        if (step.to) feet = { ...feet, [step.foot]: step.to };
        weight = step.foot;
      }
      this.landed.push(feet);
      this.weightAt.push(weight);
    }

    const groups = new Map<string, FloorMark>();
    for (const step of steps) {
      const at = this.landedAt(step);
      const key = `${step.foot}:${Math.round(at[0] * 2)}:${Math.round(at[1] * 2)}`;
      const mark = groups.get(key);
      if (mark) mark.counts.push(step.count);
      else groups.set(key, { foot: step.foot, at, counts: [step.count] });
    }
    this.marks = [...groups.values()];

    const points = this.landed.flatMap((f) => [f.left, f.right]).concat([plan.start.left, plan.start.right]);
    this.bounds = {
      minX: Math.min(...points.map((p) => p[0])),
      maxX: Math.max(...points.map((p) => p[0])),
      minY: Math.min(...points.map((p) => p[1])),
      maxY: Math.max(...points.map((p) => p[1])),
    };

    this.summaries = steps.map((step) => {
      const before = this.landed[(((step.count - 2) % countsPerCycle) + countsPerCycle) % countsPerCycle][step.foot];
      const after = this.landedAt(step);
      if (!step.to || distance(before, after) < SAME_PLACE_CM) {
        return { count: step.count, foot: step.foot, kind: "weight" as const, forward: 0, side: 0 };
      }
      if (distance(after, plan.start[step.foot]) < SAME_PLACE_CM) {
        return { count: step.count, foot: step.foot, kind: "home" as const, forward: 0, side: 0 };
      }
      return {
        count: step.count,
        foot: step.foot,
        kind: "move" as const,
        forward: direction(after[1] - before[1]),
        side: direction(after[0] - before[0]),
      };
    });
  }

  /** Posición de los pies al caer el tiempo [count] (1..N). */
  feetAtCount(count: number): Feet {
    return this.landed[count - 1];
  }

  /** Estado en [beat]: tiempos (con decimales) desde el primer 1. Da la vuelta y acepta negativos. */
  stateAt(beat: number): FootworkState {
    const counts = this.counts;
    const position = beat - Math.floor(beat / counts) * counts;
    const index = Math.min(Math.max(Math.floor(position), 0), counts - 1);
    const fraction = Math.min(Math.max(position - index, 0), 1);
    const nextIndex = (index + 1) % counts;
    const from = this.landed[index];
    const to = this.landed[nextIndex];
    const eased = smoothstep(fraction);
    const nextStep = this.stepByCount[nextIndex];
    const moving = nextStep && distance(from[nextStep.foot], to[nextStep.foot]) >= SAME_PLACE_CM ? nextStep.foot : null;
    let upcoming = { count: 1, foot: "left" as FootName };
    for (let offset = 1; offset <= counts; offset++) {
      const step = this.stepByCount[(index + offset) % counts];
      if (step) {
        upcoming = { count: step.count, foot: step.foot };
        break;
      }
    }
    return {
      feet: { left: lerp(from.left, to.left, eased), right: lerp(from.right, to.right, eased) },
      weight: this.weightAt[index],
      count: index + 1,
      moving,
      upcoming,
      upcomingAt: this.landed[upcoming.count - 1][upcoming.foot],
    };
  }

  private landedAt(step: { count: number; foot: FootName }): PointJson {
    return this.landed[step.count - 1][step.foot];
  }
}

/** Cuadrícula del piso bajo los pies (ver FloorGrid de la app). */
export interface FloorGrid {
  cellCm: number;
  xLines: number[];
  yLines: number[];
}

export const CELL_SIZES_CM = [20, 40, 80, 160];
export const MAX_CELLS = 8;

export function floorGrid(footwork: Footwork): FloorGrid {
  const b = footwork.bounds;
  const minX = b.minX - FOOT_HALF_WIDTH_CM;
  const maxX = b.maxX + FOOT_HALF_WIDTH_CM;
  const start = footwork.plan.start;
  const rowCenter = (start.left[1] + start.right[1]) / 2;
  const minY = b.minY - FOOT_HALF_LENGTH_CM;
  const maxY = b.maxY + FOOT_HALF_LENGTH_CM;
  let grid = buildGrid(CELL_SIZES_CM[0], minX, maxX, minY, maxY, rowCenter);
  for (const cell of CELL_SIZES_CM.slice(1)) {
    if (Math.max(grid.xLines.length - 1, grid.yLines.length - 1) <= MAX_CELLS) break;
    grid = buildGrid(cell, minX, maxX, minY, maxY, rowCenter);
  }
  return grid;
}

function buildGrid(cell: number, minX: number, maxX: number, minY: number, maxY: number, rowCenter: number): FloorGrid {
  const first = Math.floor(minX / cell);
  const last = Math.max(Math.ceil(maxX / cell), first + 1);
  const offset = rowCenter - cell / 2;
  const firstRow = Math.floor((minY - offset) / cell);
  const lastRow = Math.max(Math.ceil((maxY - offset) / cell), firstRow + 1);
  const range = (a: number, b: number) => Array.from({ length: b - a + 1 }, (_, i) => a + i);
  return {
    cellCm: cell,
    xLines: range(first, last).map((i) => i * cell),
    yLines: range(firstRow, lastRow).map((i) => offset + i * cell),
  };
}

/** "Izquierdo adelante", "Derecho recibe el peso, sin moverse"… como en la app. */
export function stepText(step: StepSummary): string {
  const foot = step.foot === "left" ? "Izquierdo" : "Derecho";
  if (step.kind === "weight") return `${foot} recibe el peso, sin moverse`;
  if (step.kind === "home") return `${foot} vuelve a su lugar`;
  const forward = step.forward === 1 ? "adelante" : step.forward === -1 ? "atrás" : null;
  const side = step.side === 1 ? "a la derecha" : step.side === -1 ? "a la izquierda" : null;
  if (forward && side) return `${foot} ${forward} y ${side}`;
  if (forward || side) return `${foot} ${forward ?? side}`;
  return `${foot} se acomoda en su lugar`;
}

/** Dónde queda cada pie al terminar la cuenta (para avisar si el paso no vuelve a su lugar). */
export function endOfCycle(plan: FloorJson): Feet {
  const feet: Feet = { left: plan.start.left, right: plan.start.right };
  for (const step of [...plan.steps].sort((a, b) => a.count - b.count)) {
    if (step.to) feet[step.foot] = step.to;
  }
  return feet;
}
