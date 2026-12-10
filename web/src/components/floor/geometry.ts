/*
 * Geometría de la vista superior en SVG. Las coordenadas del SVG son centímetros del piso con la
 * y invertida (en el piso, y crece hacia la pantalla; en SVG, hacia abajo): svgY = −y.
 */
import { FOOT_HALF_LENGTH_CM, FOOT_HALF_WIDTH_CM, type FloorMark } from "@/lib/choreography/floor";
import type { FootName, PointJson } from "@/lib/choreography/types";

export interface Box {
  x: number;
  y: number;
  w: number;
  h: number;
}

/**
 * Suela de un pie de 26 × 10 cm con la punta hacia la pantalla y el dedo gordo hacia adentro,
 * igual que en la app (FloorMap.solePath).
 */
export function solePath(foot: FootName, at: PointJson): string {
  const inner = foot === "right" ? 1 : -1;
  const p = (x: number, y: number) => `${(at[0] - inner * x).toFixed(2)} ${(-(at[1] + y)).toFixed(2)}`;
  return [
    `M ${p(0, -13)}`,
    `C ${p(-3.4, -13)} ${p(-3.6, -6)} ${p(-3.9, -1)}`,
    `C ${p(-4.3, 4)} ${p(-5, 8)} ${p(-4.2, 10.8)}`,
    `C ${p(-3.2, 13.6)} ${p(2.4, 14.2)} ${p(4.1, 11.6)}`,
    `C ${p(5.2, 9.8)} ${p(4.9, 5.5)} ${p(4.2, 1.5)}`,
    `C ${p(3.4, -3)} ${p(3.6, -9)} ${p(3.1, -11.2)}`,
    `C ${p(2.6, -13)} ${p(1.2, -13)} ${p(0, -13)}`,
    "Z",
  ].join(" ");
}

export function footBox(at: PointJson): Box {
  return {
    x: at[0] - FOOT_HALF_WIDTH_CM,
    y: -at[1] - FOOT_HALF_LENGTH_CM,
    w: 2 * FOOT_HALF_WIDTH_CM,
    h: 2 * FOOT_HALF_LENGTH_CM,
  };
}

function overlaps(a: Box, b: Box): boolean {
  return a.x < b.x + b.w && b.x < a.x + a.w && a.y < b.y + b.h && b.y < a.y + a.h;
}

/** Texto de los tiempos de una huella: "3·6". */
export function countsLabel(counts: number[]): string {
  return counts.join("·");
}

/**
 * Pone el número de cada huella al costado exterior; si choca con otra huella o con otro número,
 * prueba debajo, arriba y al costado interior (como la app). Devuelve el centro de cada número.
 */
export function placeLabels(marks: FloorMark[], fontCm: number, gapCm: number): Map<FloorMark, PointJson> {
  const feet = marks.map((m) => footBox(m.at));
  const taken: Box[] = [];
  const placed = new Map<FloorMark, PointJson>();
  for (const mark of marks) {
    const w = countsLabel(mark.counts).length * fontCm * 0.62;
    const h = fontCm;
    const foot = footBox(mark.at);
    const cy = foot.y + foot.h / 2;
    const cx = foot.x + foot.w / 2;
    const outerLeft = { x: foot.x - gapCm - w, y: cy - h / 2, w, h };
    const outerRight = { x: foot.x + foot.w + gapCm, y: cy - h / 2, w, h };
    const below = { x: cx - w / 2, y: foot.y + foot.h + gapCm, w, h };
    const above = { x: cx - w / 2, y: foot.y - gapCm - h, w, h };
    const candidates = mark.foot === "left" ? [outerLeft, below, above, outerRight] : [outerRight, below, above, outerLeft];
    const chosen = candidates.find((c) => !feet.some((f) => overlaps(f, c)) && !taken.some((t) => overlaps(t, c))) ?? candidates[0];
    taken.push(chosen);
    placed.set(mark, [chosen.x + w / 2, chosen.y + h / 2]);
  }
  return placed;
}
