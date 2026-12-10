import { existsSync, readdirSync, readFileSync } from "node:fs";
import { describe, expect, it } from "vitest";
// @ts-expect-error: módulo .mjs sin tipos
import { TARGET, expectedCopy, sharedFiles } from "./sync-shared.mjs";

describe("copias para la Edge Function", () => {
  it("están al día (si falla: npm run sync:shared)", () => {
    expect(existsSync(TARGET)).toBe(true);
    expect(readdirSync(TARGET).sort()).toEqual(sharedFiles());
    for (const name of sharedFiles() as string[]) {
      expect(readFileSync(TARGET + name, "utf8"), name).toBe(expectedCopy(name));
    }
  });

  it("no dependen de nada fuera de la carpeta", () => {
    for (const name of sharedFiles() as string[]) {
      const imports = [...expectedCopy(name).matchAll(/from "([^"]+)"/g)].map((m) => m[1]);
      for (const path of imports) expect(path, `${name} importa ${path}`).toMatch(/^\.\/[a-zA-Z]+\.ts$/);
    }
  });
});
