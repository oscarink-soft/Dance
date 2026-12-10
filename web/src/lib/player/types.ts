/*
 * Lo que el editor necesita de un reproductor. Hay dos: el de YouTube (IFrame API) y uno de
 * prueba con reloj propio, para las pruebas y las capturas (y donde YouTube no carga).
 */

export type PlayerStatus = "empty" | "loading" | "ready" | "playing" | "paused" | "ended" | "error";

export interface PlayerSnapshot {
  status: PlayerStatus;
  videoId: string | null;
  title: string | null;
  durationMs: number | null;
  rate: number;
  /** Código de error del reproductor de YouTube (101 y 150: no se permite insertarlo). */
  errorCode: number | null;
}

export interface Player {
  /** Dibuja el reproductor dentro de [element]. */
  mount(element: HTMLElement): void;
  load(videoId: string, startMs?: number): void;
  play(): void;
  pause(): void;
  seek(ms: number): void;
  setRate(rate: number): void;
  /** Tiempo de la canción (ms), interpolado entre las actualizaciones del reproductor. */
  currentMs(): number;
  snapshot(): PlayerSnapshot;
  subscribe(listener: () => void): () => void;
  destroy(): void;
}

export const RATES = [0.5, 0.75, 1];

export const EMPTY_SNAPSHOT: PlayerSnapshot = {
  status: "empty",
  videoId: null,
  title: null,
  durationMs: null,
  rate: 1,
  errorCode: null,
};

/** Base común: guarda el estado y avisa a quien escucha. */
export abstract class BasePlayer implements Player {
  protected state: PlayerSnapshot = EMPTY_SNAPSHOT;
  private listeners = new Set<() => void>();

  protected update(changes: Partial<PlayerSnapshot>): void {
    this.state = { ...this.state, ...changes };
    for (const listener of this.listeners) listener();
  }

  snapshot(): PlayerSnapshot {
    return this.state;
  }

  subscribe(listener: () => void): () => void {
    this.listeners.add(listener);
    return () => this.listeners.delete(listener);
  }

  abstract mount(element: HTMLElement): void;
  abstract load(videoId: string, startMs?: number): void;
  abstract play(): void;
  abstract pause(): void;
  abstract seek(ms: number): void;
  abstract setRate(rate: number): void;
  abstract currentMs(): number;
  abstract destroy(): void;
}
