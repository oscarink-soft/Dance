/*
 * Capturas del editor para docs/screenshots/fase-7 (claro y oscuro, escritorio y teléfono). El
 * reproductor es el de prueba: YouTube no participa en las capturas.
 */
import { devices, expect, test, type Page } from "@playwright/test";
import { BPM, FIRST_ONE_MS, loadSong, pausedClock, savedDraft, tapOnes, withDraft } from "./helpers";

const OUT = "../docs/screenshots/fase-7/";
const beatMs = 60_000 / BPM;

async function shot(page: Page, name: string) {
  await page.evaluate(() => document.fonts.ready);
  // Nada se sale por el costado: la página no se desplaza de lado.
  const overflow = await page.evaluate(() => document.documentElement.scrollWidth - document.documentElement.clientWidth);
  expect(overflow, `${name}: la página se sale ${overflow} px por el costado`).toBeLessThanOrEqual(0);
  await page.screenshot({ path: `${OUT}${name}.png`, fullPage: true, animations: "disabled", caret: "hide" });
}

/** Reproduce desde el inicio del tramo hasta [beat] tiempos después del primer 1 y pausa. */
async function playTo(page: Page, beat: number) {
  await page.getByRole("button", { name: "Reproducir" }).click();
  await page.clock.runFor(Math.round(FIRST_ONE_MS - 9_680 + beat * beatMs));
  await page.getByRole("button", { name: "Pausa" }).click();
}

const titled = () => savedDraft({ title: "Básico con Cali Pachanguero", description: "Para soltar el básico a 180 sin perder el 1." });

test.describe("capturas en escritorio", () => {
  test.use({ deviceScaleFactor: 2 });

  test("canción", async ({ page }) => {
    await pausedClock(page);
    await page.goto("/crear");
    await loadSong(page);
    await expect(page.getByText("Ya marcaron el tiempo de esta canción")).toBeVisible();
    await shot(page, "web-01-cancion-claro");
  });

  test("tiempo con toques", async ({ page }) => {
    await pausedClock(page);
    await page.goto("/crear");
    await loadSong(page);
    await page.getByRole("button", { name: "Siguiente: marcar el tiempo" }).click();
    await page.getByRole("button", { name: "Reproducir" }).click();
    // Después de 9 toques: el resultado, antes de usarlo.
    await tapOnes(page, 9);
    await page.clock.runFor(Math.round(0.3 * beatMs));
    await expect(page.getByTestId("fit")).toBeVisible();
    await shot(page, "web-02-tiempo-claro");
  });

  test("pasos", async ({ page }) => {
    await pausedClock(page);
    await withDraft(page, titled());
    await page.goto("/crear?paso=pasos");
    await page.getByRole("button", { name: "Tiempo 5, pie derecho" }).click();
    await playTo(page, 3.55);
    await shot(page, "web-03-pasos-claro");
  });

  test("publicar", async ({ page }) => {
    await pausedClock(page);
    await withDraft(page, titled());
    await page.goto("/crear?paso=publicar");
    await playTo(page, 8.1);
    await shot(page, "web-04-publicar-claro");
  });

  test("tiempo en oscuro", async ({ page }) => {
    await pausedClock(page);
    await withDraft(page, titled(), "dark");
    await page.goto("/crear?paso=tiempo");
    await playTo(page, 4.1);
    await shot(page, "web-05-tiempo-oscuro");
  });

  test("pasos en oscuro", async ({ page }) => {
    await pausedClock(page);
    await withDraft(page, titled(), "dark");
    await page.goto("/crear?paso=pasos");
    await page.getByRole("button", { name: "Tiempo 1, pie izquierdo" }).click();
    await playTo(page, 7.5);
    await shot(page, "web-06-pasos-oscuro");
  });
});

test.describe("capturas en teléfono", () => {
  // El tipo de navegador no se puede cambiar dentro de un grupo; el resto del Pixel 7 sí.
  const { defaultBrowserType, ...pixel } = devices["Pixel 7"];
  void defaultBrowserType;
  test.use(pixel);

  test("tiempo", async ({ page }) => {
    await pausedClock(page);
    await withDraft(page, titled());
    await page.goto("/crear?paso=tiempo");
    await playTo(page, 4.1);
    await shot(page, "web-07-telefono-tiempo-claro");
  });

  test("pasos", async ({ page }) => {
    await pausedClock(page);
    await withDraft(page, titled());
    await page.goto("/crear?paso=pasos");
    await page.getByRole("button", { name: "Tiempo 5, pie derecho" }).click();
    await playTo(page, 3.55);
    await shot(page, "web-08-telefono-pasos-claro");
  });

  test("pasos en oscuro", async ({ page }) => {
    await pausedClock(page);
    await withDraft(page, titled(), "dark");
    await page.goto("/crear?paso=pasos");
    await playTo(page, 1.5);
    await shot(page, "web-09-telefono-pasos-oscuro");
  });
});
