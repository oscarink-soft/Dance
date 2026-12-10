/* Las mismas situaciones que FootworkTest y FloorGridTest de la app. */
import { describe, expect, it } from "vitest";
import { FOOT_HALF_LENGTH_CM, FOOT_HALF_WIDTH_CM, Footwork, MAX_CELLS, endOfCycle, floorGrid, stepText } from "./floor";
import { TEMPLATES } from "./templates";
import type { FloorJson, PointJson } from "./types";

const START: FloorJson["start"] = { left: [-8, 0], right: [8, 0] };
const forwardBackPlan: FloorJson = {
  start: START,
  steps: [
    { count: 1, foot: "left", to: [-8, 16] },
    { count: 2, foot: "right" },
    { count: 3, foot: "left", to: [-8, 0] },
    { count: 5, foot: "right", to: [8, -16] },
    { count: 6, foot: "left" },
    { count: 7, foot: "right", to: [8, 0] },
  ],
};
const lateralPlan: FloorJson = {
  start: START,
  steps: [
    { count: 1, foot: "left", to: [-21, 0] },
    { count: 2, foot: "right" },
    { count: 3, foot: "left", to: [-8, 0] },
    { count: 5, foot: "right", to: [21, 0] },
    { count: 6, foot: "left" },
    { count: 7, foot: "right", to: [8, 0] },
  ],
};
const forwardBack = new Footwork(forwardBackPlan, 8);
const lateral = new Footwork(lateralPlan, 8);

function expectPoint(actual: PointJson, x: number, y: number) {
  expect(actual[0]).toBeCloseTo(x, 2);
  expect(actual[1]).toBeCloseTo(y, 2);
}

describe("Footwork", () => {
  it("al caer el 1 el izquierdo está adelante y lleva el peso", () => {
    const state = forwardBack.stateAt(0);
    expect(state.count).toBe(1);
    expectPoint(state.feet.left, -8, 16);
    expectPoint(state.feet.right, 8, 0);
    expect(state.weight).toBe("left");
    expect(state.moving).toBeNull();
    expect(state.upcoming.count).toBe(2);
    expectPoint(state.upcomingAt, 8, 0);
  });

  it("el pie viaja durante el tiempo anterior al suyo", () => {
    const state = forwardBack.stateAt(1.5);
    expect(state.count).toBe(2);
    expect(state.moving).toBe("left");
    expectPoint(state.feet.left, -8, 8);
    expect(state.weight).toBe("right");
    expect(state.upcoming.count).toBe(3);
  });

  it("el movimiento se suaviza al salir y al llegar", () => {
    expect(forwardBack.stateAt(1.25).feet.left[1]).toBeCloseTo(16 - 16 * 0.15625, 2);
    expect(forwardBack.stateAt(1.75).feet.left[1]).toBeCloseTo(16 * 0.15625, 2);
  });

  it("en la pausa del 4 el derecho ya se prepara para ir atrás en el 5", () => {
    const middle = forwardBack.stateAt(3.5);
    expect(middle.count).toBe(4);
    expect(middle.moving).toBe("right");
    expectPoint(middle.feet.right, 8, -8);
    expect(middle.upcoming.count).toBe(5);
    expectPoint(middle.upcomingAt, 8, -16);
  });

  it("del 8 al 1 da la vuelta y acepta tiempos negativos", () => {
    const state = forwardBack.stateAt(7.5);
    expect(state.count).toBe(8);
    expect(state.moving).toBe("left");
    expect(state.upcoming.count).toBe(1);
    expect(forwardBack.stateAt(-0.5)).toEqual(state);
    expect(forwardBack.stateAt(15.5)).toEqual(state);
  });

  it("antes del primer paso del ciclo el peso viene de la vuelta anterior", () => {
    const footwork = new Footwork({ start: START, steps: [{ count: 2, foot: "left" }, { count: 6, foot: "right" }] }, 8);
    expect(footwork.stateAt(0).weight).toBe("right");
    expect(footwork.stateAt(1).weight).toBe("left");
    expect(footwork.stateAt(0).upcoming.count).toBe(2);
    expect(footwork.stateAt(2).upcoming.count).toBe(6);
  });

  it("las huellas agrupan los tiempos que caen en el mismo lugar", () => {
    const marks = Object.fromEntries(forwardBack.marks.map((m) => [`${m.foot} ${m.at.join(",")}`, m.counts]));
    expect(marks).toEqual({ "left -8,16": [1], "left -8,0": [3, 6], "right 8,0": [2, 7], "right 8,-16": [5] });
  });

  it("los límites cubren todas las posiciones", () => {
    expect(forwardBack.bounds).toEqual({ minX: -8, maxX: 8, minY: -16, maxY: 16 });
    expect(lateral.bounds).toEqual({ minX: -21, maxX: 21, minY: 0, maxY: 0 });
  });

  it("cada paso se describe con su dirección", () => {
    expect(forwardBack.summaries).toEqual([
      { count: 1, foot: "left", kind: "move", forward: 1, side: 0 },
      { count: 2, foot: "right", kind: "weight", forward: 0, side: 0 },
      { count: 3, foot: "left", kind: "home", forward: 0, side: 0 },
      { count: 5, foot: "right", kind: "move", forward: -1, side: 0 },
      { count: 6, foot: "left", kind: "weight", forward: 0, side: 0 },
      { count: 7, foot: "right", kind: "home", forward: 0, side: 0 },
    ]);
    expect(lateral.summaries[0]).toMatchObject({ kind: "move", forward: 0, side: -1 });
    expect(lateral.summaries[3]).toMatchObject({ kind: "move", forward: 0, side: 1 });
  });

  it("dice los pasos con las palabras de la app", () => {
    expect(forwardBack.summaries.map(stepText)).toEqual([
      "Izquierdo adelante",
      "Derecho recibe el peso, sin moverse",
      "Izquierdo vuelve a su lugar",
      "Derecho atrás",
      "Izquierdo recibe el peso, sin moverse",
      "Derecho vuelve a su lugar",
    ]);
    expect(stepText({ count: 1, foot: "right", kind: "move", forward: 1, side: 1 })).toBe("Derecho adelante y a la derecha");
    expect(stepText({ count: 1, foot: "left", kind: "move", forward: 0, side: 0 })).toBe("Izquierdo se acomoda en su lugar");
  });

  it("acepta los pasos desordenados", () => {
    const shuffled = new Footwork({ start: START, steps: [...forwardBackPlan.steps].reverse() }, 8);
    expect(shuffled.stateAt(1.5)).toEqual(forwardBack.stateAt(1.5));
  });

  it("no acepta un plan sin pasos", () => {
    expect(() => new Footwork({ start: START, steps: [] }, 8)).toThrow();
  });
});

describe("cuadrícula del piso", () => {
  function expectCovers(footwork: Footwork) {
    const grid = floorGrid(footwork);
    const b = footwork.bounds;
    expect(grid.xLines[0]).toBeLessThanOrEqual(b.minX - FOOT_HALF_WIDTH_CM);
    expect(grid.xLines.at(-1)).toBeGreaterThanOrEqual(b.maxX + FOOT_HALF_WIDTH_CM);
    expect(grid.yLines[0]).toBeLessThanOrEqual(b.minY - FOOT_HALF_LENGTH_CM);
    expect(grid.yLines.at(-1)).toBeGreaterThanOrEqual(b.maxY + FOOT_HALF_LENGTH_CM);
  }

  it("el básico adelante y atrás usa pocos cuadros de 20 cm", () => {
    const grid = floorGrid(forwardBack);
    expect(grid.cellCm).toBe(20);
    expect(grid.xLines).toEqual([-20, 0, 20]);
    expect(grid.yLines).toEqual([-30, -10, 10, 30]);
    expectCovers(forwardBack);
  });

  it("un paso que recorre más piso usa más cuadros", () => {
    const grid = floorGrid(lateral);
    expect(grid.cellCm).toBe(20);
    expect(grid.xLines).toEqual([-40, -20, 0, 20, 40]);
    expect(grid.yLines.length - 1).toBe(3);
    expectCovers(lateral);
  });

  it("si el movimiento es muy grande los cuadros crecen para no pasar de 8 por lado", () => {
    const wide = new Footwork(
      {
        start: START,
        steps: [
          { count: 1, foot: "left", to: [-120, 60] },
          { count: 3, foot: "left", to: [-8, 0] },
          { count: 5, foot: "right", to: [120, -60] },
          { count: 7, foot: "right", to: [8, 0] },
        ],
      },
      8,
    );
    const grid = floorGrid(wide);
    expect(grid.cellCm).toBe(40);
    expect(grid.xLines.length - 1).toBeLessThanOrEqual(MAX_CELLS);
    expect(grid.yLines.length - 1).toBeLessThanOrEqual(MAX_CELLS);
    expectCovers(wide);
  });
});

describe("plantillas", () => {
  it.each(TEMPLATES.map((t) => [t.name, t] as const))("%s vuelve a su lugar al terminar la cuenta", (_name, t) => {
    expect(endOfCycle(t.floor)).toEqual({ left: t.floor.start.left, right: t.floor.start.right });
    expect(() => new Footwork(t.floor, 8)).not.toThrow();
  });
});
