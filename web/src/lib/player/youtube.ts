/*
 * Reproductor de YouTube con la IFrame API oficial. YouTube no da el tiempo al milisegundo en
 * cada consulta: el tiempo se interpola desde el último valor que informó el reproductor.
 * Reglas de YouTube que se respetan: el reproductor siempre visible (mínimo 200×200) y sin
 * esconder sus controles ni su marca.
 */
import { BasePlayer } from "./types";

interface YTPlayer {
  loadVideoById(options: { videoId: string; startSeconds?: number }): void;
  cueVideoById(options: { videoId: string; startSeconds?: number }): void;
  playVideo(): void;
  pauseVideo(): void;
  seekTo(seconds: number, allowSeekAhead: boolean): void;
  setPlaybackRate(rate: number): void;
  getCurrentTime(): number;
  getDuration(): number;
  getVideoData?(): { title?: string };
  destroy(): void;
}

interface YTNamespace {
  Player: new (
    element: HTMLElement,
    options: {
      width?: string;
      height?: string;
      videoId?: string;
      playerVars?: Record<string, string | number>;
      events?: Record<string, (event: { data: number; target: YTPlayer }) => void>;
    },
  ) => YTPlayer;
}

declare global {
  interface Window {
    YT?: YTNamespace;
    onYouTubeIframeAPIReady?: () => void;
  }
}

let apiPromise: Promise<YTNamespace> | null = null;

function loadApi(): Promise<YTNamespace> {
  if (window.YT?.Player) return Promise.resolve(window.YT);
  apiPromise ??= new Promise((resolve, reject) => {
    const previous = window.onYouTubeIframeAPIReady;
    window.onYouTubeIframeAPIReady = () => {
      previous?.();
      resolve(window.YT!);
    };
    const script = document.createElement("script");
    script.src = "https://www.youtube.com/iframe_api";
    script.onerror = () => {
      apiPromise = null;
      reject(new Error("No se pudo cargar el reproductor de YouTube."));
    };
    document.head.append(script);
  });
  return apiPromise;
}

const STATE_ENDED = 0;
const STATE_PLAYING = 1;
const STATE_PAUSED = 2;
/** Más diferencia que esto entre lo interpolado y lo informado: se corrige de golpe (un salto). */
const RESYNC_MS = 120;

export class YouTubePlayer extends BasePlayer {
  private player: YTPlayer | null = null;
  private host: HTMLElement | null = null;
  private pending: { videoId: string; startMs: number } | null = null;
  private anchor = { songMs: 0, at: 0, reported: -1 };

  mount(element: HTMLElement): void {
    this.host = element;
    if (this.pending) this.create(this.pending.videoId, this.pending.startMs);
  }

  load(videoId: string, startMs = 0): void {
    this.update({ status: "loading", videoId, title: null, durationMs: null, errorCode: null });
    this.anchor = { songMs: startMs, at: performance.now(), reported: -1 };
    if (!this.host) {
      this.pending = { videoId, startMs };
      return;
    }
    if (this.player) this.player.cueVideoById({ videoId, startSeconds: startMs / 1000 });
    else this.create(videoId, startMs);
  }

  private create(videoId: string, startMs: number): void {
    const host = this.host!;
    const target = document.createElement("div");
    host.replaceChildren(target);
    loadApi()
      .then((YT) => {
        this.player = new YT.Player(target, {
          width: "100%",
          height: "100%",
          videoId,
          playerVars: { playsinline: 1, rel: 0, start: Math.floor(startMs / 1000), origin: window.location.origin },
          events: {
            onReady: (event) => this.onReady(event.target),
            onStateChange: (event) => this.onState(event.data),
            onError: (event) => this.update({ status: "error", errorCode: event.data }),
            onPlaybackRateChange: (event) => this.update({ rate: event.data }),
          },
        });
      })
      .catch(() => this.update({ status: "error", errorCode: -1 }));
  }

  private onReady(player: YTPlayer): void {
    this.player = player;
    this.update({
      status: this.state.status === "error" ? "error" : "ready",
      durationMs: Math.round(player.getDuration() * 1000) || null,
      title: player.getVideoData?.().title ?? null,
    });
  }

  private onState(state: number): void {
    const player = this.player;
    if (!player) return;
    const durationMs = Math.round(player.getDuration() * 1000) || this.state.durationMs;
    const title = player.getVideoData?.().title || this.state.title;
    this.resync(true);
    if (state === STATE_PLAYING) this.update({ status: "playing", durationMs, title });
    else if (state === STATE_PAUSED) this.update({ status: "paused", durationMs, title });
    else if (state === STATE_ENDED) this.update({ status: "ended", durationMs, title });
  }

  play(): void {
    this.player?.playVideo();
  }

  pause(): void {
    this.player?.pauseVideo();
  }

  seek(ms: number): void {
    this.player?.seekTo(ms / 1000, true);
    this.anchor = { songMs: ms, at: performance.now(), reported: -1 };
    this.update({});
  }

  setRate(rate: number): void {
    this.resync(true);
    this.player?.setPlaybackRate(rate);
    this.update({ rate });
  }

  currentMs(): number {
    this.resync(false);
    if (this.state.status !== "playing") return this.anchor.songMs;
    return this.anchor.songMs + (performance.now() - this.anchor.at) * this.state.rate;
  }

  /** Toma un nuevo punto de partida cuando el reproductor informa un tiempo distinto. */
  private resync(force: boolean): void {
    const player = this.player;
    if (!player) return;
    const reportedMs = player.getCurrentTime() * 1000;
    if (!force && reportedMs === this.anchor.reported) return;
    const now = performance.now();
    const playing = this.state.status === "playing";
    const predicted = playing ? this.anchor.songMs + (now - this.anchor.at) * this.state.rate : this.anchor.songMs;
    // Mientras suena, se avanza suave hacia lo informado; si salta mucho (búsqueda), se toma tal cual.
    const songMs = playing && !force && Math.abs(predicted - reportedMs) < RESYNC_MS ? (predicted + reportedMs) / 2 : reportedMs;
    this.anchor = { songMs, at: now, reported: reportedMs };
  }

  destroy(): void {
    this.player?.destroy();
    this.player = null;
    this.host?.replaceChildren();
    this.host = null;
  }
}
