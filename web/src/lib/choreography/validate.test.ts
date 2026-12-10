import { describe, expect, it } from "vitest";
import { patch, readFixture } from "../../test/sharedFixtures";
import { validateLesson } from "./validate";

interface ValidationCase {
  caso: string;
  cambios: Record<string, unknown>;
  valida: boolean;
  menciona?: string;
}

const fixtures = readFixture<{ base: unknown; casos: ValidationCase[] }>("validacion.json");

describe("validador compartido con la app", () => {
  it("tiene los casos de docs/fixtures/coreografia/validacion.json", () => {
    expect(fixtures.casos.length).toBeGreaterThanOrEqual(30);
  });

  it.each(fixtures.casos.map((c) => [c.caso, c] as const))("%s", (_name, testCase) => {
    const errors = validateLesson(patch(fixtures.base, testCase.cambios));
    if (testCase.valida) {
      expect(errors).toEqual([]);
    } else {
      expect(errors).toHaveLength(1);
      expect(errors[0]).toContain(testCase.menciona);
    }
  });
});

describe("validador", () => {
  const base = fixtures.base as Record<string, unknown>;

  it("rechaza lo que no es un objeto", () => {
    expect(validateLesson(null)[0]).toContain("la lección debe ser un objeto");
    expect(validateLesson([])[0]).toContain("la lección debe ser un objeto");
  });

  it("nombra el campo cuando el tipo no es el esperado", () => {
    expect(validateLesson({ ...base, bpm: "180" })[0]).toBe("JSON no válido: bpm debe ser un número entero");
    expect(validateLesson({ ...base, title: { es: 3 } })[0]).toContain("title debe ser un objeto de textos");
  });

  it("no acepta video del instructor en una coreografía de la comunidad", () => {
    expect(validateLesson({ ...base, video: { file: "x.mp4" } })[0]).toContain("video:");
  });

  it("ignora campos que no conoce, como la app", () => {
    expect(validateLesson({ ...base, otraCosa: true })).toEqual([]);
  });
});
