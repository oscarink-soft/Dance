import { describe, expect, it } from "vitest";
import { fitTaps } from "./tapTempo";

/** Toques en cada 1 de una cuenta de 8 a [bpm], desde [firstOneMs], con [jitter] por toque. */
function taps(bpm: number, firstOneMs: number, count: number, jitter: (i: number) => number = () => 0): number[] {
  const period = (60_000 * 8) / bpm;
  return Array.from({ length: count }, (_, i) => firstOneMs + i * period + jitter(i));
}

describe("marcar el tiempo con toques", () => {
  it("toques exactos dan el tempo y el primer 1", () => {
    const fit = fitTaps(taps(180, 12_340, 6), 8);
    expect(fit).toEqual({ kind: "fit", bpm: 180, firstOneMs: 12_340, spreadMs: 0, used: 6, discarded: 0 });
  });

  it("la recta reparte el error de cada toque", () => {
    const wobble = [12, -9, 15, -14, 6, -10, 8, -8];
    const fit = fitTaps(taps(96, 5_000, 8, (i) => wobble[i]), 8);
    expect(fit.kind).toBe("fit");
    if (fit.kind !== "fit") return;
    expect(fit.bpm).toBeCloseTo(96, 0);
    expect(Math.abs(fit.firstOneMs - 5_000)).toBeLessThan(15);
    expect(fit.spreadMs).toBeLessThan(15);
  });

  it("descarta un toque que se fue lejos", () => {
    const fit = fitTaps(taps(120, 2_000, 8, (i) => (i === 4 ? 300 : 0)), 8);
    expect(fit).toMatchObject({ kind: "fit", bpm: 120, firstOneMs: 2_000, used: 7, discarded: 1 });
  });

  it("tolera un 1 que faltó", () => {
    const all = taps(150, 1_000, 8);
    const fit = fitTaps([...all.slice(0, 3), ...all.slice(4)], 8);
    expect(fit).toMatchObject({ kind: "fit", bpm: 150, firstOneMs: 1_000, used: 7 });
  });

  it("un toque doble cuenta una vez", () => {
    const all = taps(150, 1_000, 6);
    const fit = fitTaps([...all, all[2] + 90], 8);
    expect(fit).toMatchObject({ kind: "fit", bpm: 150, firstOneMs: 1_000, used: 6 });
  });

  it("también se puede tocar cada tiempo", () => {
    const period = 60_000 / 100;
    const fit = fitTaps(Array.from({ length: 12 }, (_, i) => 700 + i * period), 1);
    expect(fit).toMatchObject({ kind: "fit", bpm: 100, firstOneMs: 700 });
  });

  it("pide más toques si hay menos de 4", () => {
    expect(fitTaps(taps(120, 0, 3), 8)).toEqual({ kind: "few", used: 3 });
  });

  it("pide repetir si los toques no fueron parejos", () => {
    const wild = [0, 90, -80, 100, -95, 85, -90, 95];
    expect(fitTaps(taps(120, 0, 8, (i) => wild[i]), 8).kind).toBe("uneven");
  });

  it("avisa si el tempo queda fuera de 40–240", () => {
    const fit = fitTaps([0, 500, 1000, 1500, 2000], 8);
    expect(fit).toEqual({ kind: "outOfRange", bpm: 960 });
  });

  it("no importa el orden en que lleguen", () => {
    expect(fitTaps(taps(180, 12_340, 6).reverse(), 8)).toMatchObject({ kind: "fit", bpm: 180, firstOneMs: 12_340 });
  });
});
