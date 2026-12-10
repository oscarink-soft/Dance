import { describe, expect, it } from "vitest";
import { closeCycle, footBefore, nudgeTarget, openFeet, setFoot, setTarget, snapPoint } from "./editFloor";
import { template } from "./templates";
import type { FloorJson } from "./types";

const basico: FloorJson = template("basico").floor;

describe("editor de pasos", () => {
  it("ajusta las posiciones a 5 cm y al límite del piso", () => {
    expect(snapPoint([-7.4, 13])).toEqual([-5, 15]);
    expect(snapPoint([-1, 2])).toEqual([0, 0]);
    expect(Object.is(snapPoint([-1, 0])[0], -0)).toBe(false);
    expect(snapPoint([999, -999])).toEqual([300, -300]);
  });

  it("sabe dónde está cada pie antes de un tiempo", () => {
    expect(footBefore(basico, 1, "left")).toEqual([-8, 0]);
    expect(footBefore(basico, 2, "left")).toEqual([-8, 16]);
    expect(footBefore(basico, 7, "right")).toEqual([8, -16]);
  });

  it("agregar un pie en un tiempo vacío empieza sin moverse", () => {
    const floor = setFoot(basico, 4, "left");
    expect(floor.steps.map((s) => s.count)).toEqual([1, 2, 3, 4, 5, 6, 7]);
    expect(floor.steps[3]).toEqual({ count: 4, foot: "left" });
    expect(basico.steps).toHaveLength(6);
  });

  it("cambiar de pie quita el destino y quitar el paso deja el tiempo libre", () => {
    expect(setFoot(basico, 1, "right").steps[0]).toEqual({ count: 1, foot: "right" });
    expect(setFoot(basico, 1, null).steps.map((s) => s.count)).toEqual([2, 3, 5, 6, 7]);
    expect(setFoot(basico, 1, "left")).toBe(basico);
  });

  it("mover el pie a donde ya estaba lo vuelve un cambio de peso", () => {
    expect(setTarget(basico, 1, [-8, 0]).steps[0]).toEqual({ count: 1, foot: "left" });
    expect(setTarget(basico, 2, [12, 21]).steps[1]).toEqual({ count: 2, foot: "right", to: [10, 20] });
    expect(setTarget(basico, 4, [0, 0])).toBe(basico);
  });

  it("las flechas mueven el destino 5 cm", () => {
    expect(nudgeTarget(basico, 1, 0, 1).steps[0].to).toEqual([-10, 20]);
    expect(nudgeTarget(basico, 2, 1, 0).steps[1].to).toEqual([15, 0]);
  });

  it("avisa qué pie no vuelve a su lugar y lo arregla en su último paso", () => {
    expect(openFeet(basico)).toEqual([]);
    const open = setTarget(basico, 3, [-8, 30]);
    expect(openFeet(open)).toEqual([{ foot: "left", end: [-10, 30], start: [-8, 0] }]);
    expect(setTarget(basico, 3, [-10, 1]).steps[2].to).toEqual([-8, 0]);
    expect(setTarget(basico, 3, [-3, 0]).steps[2].to).toEqual([-5, 0]);
    const fixed = closeCycle(open);
    expect(openFeet(fixed)).toEqual([]);
    expect(fixed.steps.find((s) => s.count === 3)).toEqual({ count: 3, foot: "left", to: [-10, 30] });
    expect(fixed.steps.find((s) => s.count === 6)).toEqual({ count: 6, foot: "left", to: [-8, 0] });
  });
});
