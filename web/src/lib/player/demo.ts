/*
 * Reproductor de prueba: no muestra video, solo lleva el tiempo como si sonara una canción.
 * Sirve para las pruebas automáticas y las capturas (Playwright controla el reloj), y se elige
 * con NEXT_PUBLIC_PLAYER=demo. Nunca se usa en el sitio publicado.
 */
import { BasePlayer } from "./types";

export const DEMO_DURATION_MS = 214_000;
/** Ids con los que el reproductor de prueba imita los errores de YouTube. */
export const DEMO_ERRORS: Record<string, number> = { noEmbed_150: 150, private_100: 100 };
export const DEMO_TITLES: Record<string, string> = {
  "Ab3_x-9KLm0": "Cali Pachanguero (versión de estudio)",
};

export class DemoPlayer extends BasePlayer {
  private element: HTMLElement | null = null;
  private baseMs = 0;
  private startedAt: number | null = null;

  mount(element: HTMLElement): void {
    this.element = element;
    this.render();
  }

  load(videoId: string, startMs = 0): void {
    this.startedAt = null;
    this.baseMs = startMs;
    const error = DEMO_ERRORS[videoId];
    this.update({
      status: error ? "error" : "ready",
      videoId,
      title: error ? null : (DEMO_TITLES[videoId] ?? "Canción de prueba"),
      durationMs: error ? null : DEMO_DURATION_MS,
      errorCode: error ?? null,
    });
    this.render();
  }

  play(): void {
    if (this.state.status === "error" || this.state.status === "empty" || this.startedAt !== null) return;
    if (this.baseMs >= DEMO_DURATION_MS) this.baseMs = 0;
    this.startedAt = performance.now();
    this.update({ status: "playing" });
  }

  pause(): void {
    if (this.startedAt === null) return;
    this.baseMs = this.currentMs();
    this.startedAt = null;
    this.update({ status: "paused" });
  }

  seek(ms: number): void {
    this.baseMs = Math.max(0, Math.min(ms, DEMO_DURATION_MS));
    if (this.startedAt !== null) this.startedAt = performance.now();
    this.update({});
  }

  setRate(rate: number): void {
    this.baseMs = this.currentMs();
    if (this.startedAt !== null) this.startedAt = performance.now();
    this.update({ rate });
  }

  currentMs(): number {
    if (this.startedAt === null) return this.baseMs;
    const ms = this.baseMs + (performance.now() - this.startedAt) * this.state.rate;
    if (ms >= DEMO_DURATION_MS) {
      this.baseMs = DEMO_DURATION_MS;
      this.startedAt = null;
      queueMicrotask(() => this.update({ status: "ended" }));
      return DEMO_DURATION_MS;
    }
    return ms;
  }

  destroy(): void {
    this.element?.replaceChildren();
    this.element = null;
  }

  private render(): void {
    if (!this.element) return;
    const box = document.createElement("div");
    box.className = "demo-player";
    const label = document.createElement("p");
    label.className = "demo-player-label";
    label.textContent = "Reproductor de prueba";
    const title = document.createElement("p");
    title.className = "demo-player-title";
    title.textContent = this.state.title ?? (this.state.videoId ? "" : "Pega el enlace de una canción");
    const note = document.createElement("p");
    note.className = "demo-player-note";
    note.textContent = "Aquí va el video de YouTube. En las pruebas el tiempo corre sin sonido.";
    box.append(label, title, note);
    this.element.replaceChildren(box);
  }
}
