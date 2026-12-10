import { expect, test } from "@playwright/test";
import { fitTaps } from "../src/lib/choreography/tapTempo";
import { formatBpm, formatMs } from "../src/lib/format/time";
import { BPM, FIRST_ONE_MS, loadSong, pausedClock, savedDraft, tapOnes, withDraft } from "./helpers";

test.describe("editor de coreografías", () => {
  test("marca el tiempo con toques y la cuenta sigue a la canción", async ({ page }) => {
    await pausedClock(page);
    await page.goto("/crear");
    await loadSong(page);
    await expect(page.getByText("Cali Pachanguero (versión de estudio)").last()).toBeVisible();
    await expect(page.getByText("Ya marcaron el tiempo de esta canción")).toBeVisible();

    await page.getByRole("button", { name: "Siguiente: marcar el tiempo" }).click();
    await page.getByRole("button", { name: "Reproducir" }).click();
    const taps = await tapOnes(page, 8);
    await expect(page.getByTestId("tap-pad")).toContainText("8 toques");
    // El sitio ajusta los toques igual que la función probada aparte; la recta cae cerca de lo real.
    const expected = fitTaps(taps, 8);
    if (expected.kind !== "fit") throw new Error("los toques de la prueba deberían ajustarse");
    expect(Math.abs(expected.bpm - BPM)).toBeLessThan(0.1);
    expect(Math.abs(expected.firstOneMs - FIRST_ONE_MS)).toBeLessThan(10);
    const fit = page.getByTestId("fit");
    await expect(fit).toContainText(`${formatBpm(expected.bpm)} bpm`);
    await expect(fit).toContainText(formatMs(expected.firstOneMs));

    await fit.getByRole("button", { name: "Usar este tiempo" }).click();
    await expect(page.getByLabel("Tempo (bpm)")).toHaveValue(String(expected.bpm));
    await expect(page.getByLabel("Primer 1")).toHaveValue(formatMs(expected.firstOneMs));
    // La entrada empieza una vuelta antes del primer 1.
    const start = Math.round(expected.firstOneMs - (60_000 * 8) / expected.bpm);
    await expect(page.getByLabel("Empieza")).toHaveValue(formatMs(start));

    // En el primer 1 la cuenta dice 1; medio tiempo después del 3, dice 3.
    await page.getByRole("button", { name: "Pausa" }).click();
    await page.getByRole("button", { name: "Ir al primer 1" }).click();
    await page.getByRole("button", { name: "Reproducir" }).click();
    const beatMs = 60_000 / expected.bpm;
    await page.clock.runFor(Math.round(4 * beatMs) + 20);
    await expect(page.getByTestId("count")).toHaveText("1");
    await page.clock.runFor(Math.round(2.5 * beatMs));
    await expect(page.getByTestId("count")).toHaveText("3");
  });

  test("ajuste fino del primer 1 y cambios de tempo", async ({ page }) => {
    await pausedClock(page);
    await withDraft(page, savedDraft({ song: { ...savedDraft().song, timing: { bpm: BPM, firstOneMs: FIRST_ONE_MS } } }));
    await page.goto("/crear?paso=tiempo");
    await page.getByRole("button", { name: "+10 ms" }).click();
    await page.getByRole("button", { name: "+10 ms" }).click();
    await page.getByRole("button", { name: "−10 ms" }).click();
    await expect(page.getByLabel("Primer 1")).toHaveValue("0:12.350");
    await page.getByLabel("Primer 1").fill("0:12.3");
    await page.getByLabel("Primer 1").press("Enter");
    await expect(page.getByLabel("Primer 1")).toHaveValue("0:12.300");

    // La canción empieza en el tramo (9.68 s); a los 60 s se agrega un cambio de tempo.
    await page.getByRole("button", { name: "Reproducir" }).click();
    await page.clock.runFor(60_000 - 9_680);
    await page.getByRole("button", { name: "Pausa" }).click();
    await page.getByRole("button", { name: "Agregar un cambio en el momento actual" }).click();
    const change = page.locator(".change");
    await expect(change).toHaveCount(1);
    // Se ajusta al tiempo más cercano: 12.300 s + 143 tiempos a 180.4 bpm = 59.861 s.
    await expect(change).toContainText("desde 0:59.861");
    await change.getByRole("spinbutton").fill("182");
    await expect(page.getByLabel(/Tempo desde/)).toHaveValue("182");
    await page.getByRole("button", { name: /Quitar el cambio/ }).click();
    await expect(change).toHaveCount(0);
  });

  test("el tramo debe durar una vuelta después del primer 1", async ({ page }) => {
    await withDraft(page, savedDraft({ song: { ...savedDraft().song, timing: { bpm: BPM, firstOneMs: FIRST_ONE_MS } } }));
    await page.goto("/crear?paso=tiempo");
    await page.getByLabel("Termina").fill("0:13");
    await page.getByLabel("Termina").press("Enter");
    await expect(page.locator(".editor [role=alert]")).toContainText("el tramo debe durar al menos una vuelta");
  });

  test("dibuja un paso en el piso y avisa si no vuelve a su lugar", async ({ page }) => {
    await withDraft(page, savedDraft());
    await page.goto("/crear?paso=pasos");
    await page.getByRole("button", { name: "Tiempo 4, sin paso" }).click();
    await page.getByRole("group", { name: "Pie del tiempo 4" }).getByRole("button", { name: "Derecho" }).click();
    await expect(page.locator(".words")).toContainText("Derecho recibe el peso, sin moverse");

    // Las flechas mueven el pie 5 cm: dos a la derecha = 10 cm.
    const floor = page.getByTestId("floor-editor");
    await floor.focus();
    await floor.press("ArrowRight");
    await floor.press("ArrowRight");
    await expect(page.locator(".words")).toContainText("Derecho a la derecha");
    await expect(page.locator(".editor [role=alert]")).toHaveCount(0);

    // Si el último paso del derecho no lo regresa, el paso no se puede repetir.
    await page.getByRole("button", { name: "Tiempo 7, pie derecho" }).click();
    await floor.focus();
    await floor.press("ArrowUp");
    await floor.press("ArrowUp");
    await expect(page.locator(".editor [role=alert]")).toContainText("El pie derecho no vuelve a su lugar");
    await expect(page.getByRole("button", { name: "Siguiente: publicar" })).toBeDisabled();
    await page.getByRole("button", { name: "Que vuelva en su último paso" }).click();
    await expect(page.locator(".editor [role=alert]")).toHaveCount(0);

    // Clic en el piso: el pie del tiempo 1 cae donde se hizo clic (ajustado a 5 cm).
    await page.getByRole("button", { name: "Tiempo 1, pie izquierdo" }).click();
    const box = (await floor.boundingBox())!;
    await floor.click({ position: { x: box.width * 0.3, y: box.height * 0.3 } });
    await expect(page.locator(".words li").first()).toContainText("Izquierdo adelante y a la izquierda");
  });

  test("plantillas y pasos en palabras", async ({ page }) => {
    await withDraft(page, savedDraft());
    await page.goto("/crear?paso=pasos");
    await page.getByRole("button", { name: "Básico lateral" }).click();
    await expect(page.locator(".words li").first()).toContainText("Izquierdo a la izquierda");
    await page.getByRole("button", { name: "Marcar en su lugar" }).click();
    await expect(page.locator(".words li")).toHaveCount(6);
    await expect(page.locator(".words li").first()).toContainText("Izquierdo recibe el peso, sin moverse");
  });

  test("publicar dice qué falta y lleva al paso", async ({ page }) => {
    await withDraft(page, savedDraft({ song: null }));
    await page.goto("/crear?paso=publicar");
    await expect(page.locator(".problems")).toContainText("Elige la canción de YouTube.");
    await page.getByRole("button", { name: "Ir a Canción" }).click();
    await expect(page.getByRole("heading", { name: "La canción" })).toBeVisible();
  });

  test("con todo listo, la revisión no encuentra problemas", async ({ page }) => {
    await withDraft(page, savedDraft());
    await page.goto("/crear?paso=publicar");
    await expect(page.locator(".problems")).toContainText("El título debe tener entre 3 y 80 caracteres.");
    await page.getByLabel("Título").fill("Básico con Cali Pachanguero");
    await expect(page.getByText("Todo en orden: la coreografía se puede publicar.")).toBeVisible();
    await expect(page.getByRole("heading", { level: 1 })).toHaveText("Básico con Cali Pachanguero");
    // Sin conexión a la comunidad no se publica todavía.
    await expect(page.getByRole("button", { name: "Publicar coreografía" })).toBeDisabled();
  });

  test("el borrador se guarda en el navegador", async ({ page }) => {
    await page.goto("/crear?paso=publicar");
    await page.getByLabel("Título").fill("Mi primera coreografía");
    await expect(page.getByText("Guardado en este navegador")).toBeVisible();
    await page.reload();
    await expect(page.getByLabel("Título")).toHaveValue("Mi primera coreografía");
  });

  test("avisa si el video no se puede ver fuera de YouTube", async ({ page }) => {
    await page.goto("/crear");
    await loadSong(page, "https://www.youtube.com/watch?v=noEmbed_150");
    await expect(page.locator(".editor [role=alert]")).toContainText("no permite verlo fuera de YouTube");
    await expect(page.getByRole("button", { name: "Siguiente: marcar el tiempo" })).toBeDisabled();
  });

  test("rechaza enlaces que no son de un video de YouTube", async ({ page }) => {
    await page.goto("/crear");
    await loadSong(page, "https://www.tiktok.com/@alguien/video/123");
    await expect(page.locator(".editor [role=alert]")).toContainText("No es un enlace de un video de YouTube");
  });

  test("el tema oscuro se recuerda", async ({ page }) => {
    await page.goto("/crear");
    await page.getByRole("button", { name: "Oscuro" }).click();
    await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
    await page.reload();
    await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
    await page.getByRole("button", { name: "Claro" }).click();
    await expect(page.locator("html")).not.toHaveAttribute("data-theme", "dark");
  });
});
