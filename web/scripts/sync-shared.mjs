// Copia la lógica de las coreografías (web/src/lib/choreography) a supabase/functions/_shared,
// para que la Edge Function "publish" valide con el mismo código que el sitio.
// Uso: npm run sync:shared   (la prueba sync-shared.test.ts falla si las copias quedaron viejas)
import { mkdirSync, readdirSync, readFileSync, rmSync, writeFileSync } from "node:fs";
import { fileURLToPath } from "node:url";

export const SOURCE = fileURLToPath(new URL("../src/lib/choreography/", import.meta.url));
export const TARGET = fileURLToPath(new URL("../../supabase/functions/_shared/choreography/", import.meta.url));
export const HEADER =
  "// Generado por web/scripts/sync-shared.mjs desde web/src/lib/choreography: no lo edites aquí.\n";

/** Archivos que se copian: el código, sin las pruebas. */
export function sharedFiles() {
  return readdirSync(SOURCE)
    .filter((name) => name.endsWith(".ts") && !name.endsWith(".test.ts"))
    .sort();
}

export function expectedCopy(name) {
  return HEADER + readFileSync(SOURCE + name, "utf8");
}

if (import.meta.url === `file://${process.argv[1]}`) {
  rmSync(TARGET, { recursive: true, force: true });
  mkdirSync(TARGET, { recursive: true });
  for (const name of sharedFiles()) writeFileSync(TARGET + name, expectedCopy(name));
  console.log(`Copiados ${sharedFiles().length} archivos a ${TARGET}`);
}
