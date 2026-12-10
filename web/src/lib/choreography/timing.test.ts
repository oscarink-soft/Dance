import { describe, expect, it } from "vitest";
import { readFixture } from "../../test/sharedFixtures";
import { beatAt, bpmAt, countAt, timeOfBeat } from "./timing";
import type { SongTimingJson } from "./types";

interface TimingCase {
  caso: string;
  timing: SongTimingJson;
  countsPerCycle: number;
  puntos: { ms: number; beat?: number; count: number }[];
}

const fixtures = readFixture<{ casos: TimingCase[] }>("tiempos.json");

describe("cuenta compartida con la app", () => {
  it.each(fixtures.casos.map((c) => [c.caso, c] as const))("%s", (_name, testCase) => {
    for (const point of testCase.puntos) {
      expect(countAt(testCase.timing, point.ms, testCase.countsPerCycle), `cuenta en ${point.ms} ms`).toBe(point.count);
      if (point.beat !== undefined) {
        expect(Math.abs(beatAt(testCase.timing, point.ms) - point.beat), `tiempo en ${point.ms} ms`).toBeLessThan(1e-6);
        expect(Math.abs(timeOfBeat(testCase.timing, point.beat) - point.ms), `instante del tiempo ${point.beat}`).toBeLessThan(1e-3);
      }
    }
  });
});

describe("tempo", () => {
  const timing: SongTimingJson = { bpm: 120, firstOneMs: 0, segments: [{ fromMs: 2000, bpm: 60 }] };

  it("cambia en el instante marcado", () => {
    expect(bpmAt(timing, 1999)).toBe(120);
    expect(bpmAt(timing, 2000)).toBe(60);
  });

  it("es continuo: el cambio no salta tiempos", () => {
    expect(beatAt(timing, 2000)).toBeCloseTo(4, 9);
    expect(beatAt(timing, 3000)).toBeCloseTo(5, 9);
  });
});
