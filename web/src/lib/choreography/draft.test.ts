import { describe, expect, it } from "vitest";
import { draftProblems, draftToLesson, emptyDraft, parseDraft, stepCounts, type Draft } from "./draft";
import { validateLesson } from "./validate";

function complete(): Draft {
  return {
    ...emptyDraft(),
    title: "Básico con Cali Pachanguero",
    description: "Para practicar el básico a 180.",
    song: {
      youtube: "Ab3_x-9KLm0",
      startMs: 12_000,
      endMs: 95_000,
      timing: { bpm: 180.4, firstOneMs: 12_340, segments: [{ fromMs: 60_000, bpm: 182 }] },
    },
  };
}

describe("borrador", () => {
  it("uno completo da una lección v2 válida", () => {
    const lesson = draftToLesson(complete(), "c-x7k2m9p4q1");
    expect(validateLesson(lesson)).toEqual([]);
    expect(lesson).toMatchObject({
      formatVersion: 2,
      id: "c-x7k2m9p4q1",
      bpm: 180,
      countsPerCycle: 8,
      stepCounts: [1, 2, 3, 5, 6, 7],
      title: { es: "Básico con Cali Pachanguero" },
      song: { youtube: "Ab3_x-9KLm0", startMs: 12_000, endMs: 95_000 },
    });
    expect(draftProblems(complete())).toEqual([]);
  });

  it("sin cambios de tempo no escribe segments", () => {
    const draft = complete();
    draft.song!.timing!.segments = [];
    expect(draftToLesson(draft).song!.timing).toEqual({ bpm: 180.4, firstOneMs: 12_340 });
  });

  it("dice qué falta, en el orden del editor", () => {
    expect(draftProblems(emptyDraft()).map((p) => p.step)).toEqual(["song", "publish"]);
    const noTiming = { ...complete(), song: { ...complete().song!, timing: null } };
    expect(draftProblems(noTiming)[0]).toEqual({ step: "timing", text: "Marca el tiempo: toca en cada 1 de la canción." });
    const noEnd = { ...complete(), song: { ...complete().song!, endMs: null } };
    expect(draftProblems(noEnd)[0].step).toBe("timing");
    expect(draftProblems({ ...complete(), title: "ab" })[0].text).toContain("entre 3 y 80");
  });

  it("sin canción la lección queda sin song y el validador no se queja de eso", () => {
    const lesson = draftToLesson({ ...complete(), song: null });
    expect(lesson.song).toBeUndefined();
    expect(lesson.bpm).toBe(0);
  });

  it("los tiempos con paso salen de los pasos", () => {
    expect(stepCounts({ start: { left: [0, 0], right: [0, 0] }, steps: [{ count: 5, foot: "left" }, { count: 1, foot: "right" }] })).toEqual([1, 5]);
  });

  it("lee lo guardado y descarta lo que no entiende", () => {
    expect(parseDraft(JSON.parse(JSON.stringify(complete())))).toEqual(complete());
    expect(parseDraft(null)).toEqual(emptyDraft());
    const broken = parseDraft({ title: 3, style: "Salsa!", level: "pro", floor: { steps: [] }, song: { youtube: 1 } });
    expect(broken).toEqual(emptyDraft());
  });
});
