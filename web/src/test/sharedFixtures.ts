/*
 * Casos compartidos con la app (docs/fixtures/coreografia): los mismos archivos prueban el
 * validador y la cuenta de los dos lados. Misma lectura que SharedFixtures.kt.
 */
import { readFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

const folder = fileURLToPath(new URL("../../../docs/fixtures/coreografia/", import.meta.url));

export function readFixture<T = Record<string, unknown>>(name: string): T {
  return JSON.parse(readFileSync(folder + name, "utf8")) as T;
}

type Json = unknown;
type Step = { key: string } | { index: number };

function parsePath(path: string): Step[] {
  return path.split(".").flatMap((part) => {
    const key = part.split("[")[0];
    const indexes = [...part.matchAll(/\[(\d+)]/g)].map((m) => ({ index: Number(m[1]) }));
    return [{ key }, ...indexes];
  });
}

function set(element: Json, path: Step[], value: Json): Json {
  const [step, ...rest] = path;
  if ("key" in step) {
    const obj: Record<string, Json> =
      typeof element === "object" && element !== null && !Array.isArray(element) ? { ...(element as Record<string, Json>) } : {};
    const updated = rest.length === 0 ? value : set(obj[step.key], rest, value);
    if (updated === null || updated === undefined) delete obj[step.key];
    else obj[step.key] = updated;
    return obj;
  }
  const list = [...(element as Json[])];
  list[step.index] = rest.length === 0 ? value : set(list[step.index], rest, value);
  return list;
}

/** Copia de [base] con [changes]: cada clave es una ruta como `song.timing.bpm` o `floor.steps[0].foot`; null quita el campo. */
export function patch(base: Json, changes: Record<string, Json>): Json {
  return Object.entries(changes).reduce((json, [path, value]) => set(json, parsePath(path), value), base);
}
