/*
 * Clic en cada tiempo de la canción, para revisar a oído que el tiempo marcado cae justo. El 1
 * suena más agudo. Se programa con Web Audio un poco antes de cada tiempo (no con setTimeout,
 * que se atrasa).
 */
import { beatAt, timeOfBeat } from "../choreography/timing";
import type { SongTimingJson } from "../choreography/types";

const LOOKAHEAD_MS = 150;

export class Metronome {
  private context: AudioContext | null = null;
  private nextBeat: number | null = null;
  private lastSongMs = 0;

  /** Llamar en cada cuadro mientras el metrónomo está prendido. */
  tick(songMs: number, playing: boolean, rate: number, timing: SongTimingJson, countsPerCycle: number): void {
    // Una búsqueda (o la pausa) reinicia la programación.
    if (!playing || songMs < this.lastSongMs - 50 || songMs > this.lastSongMs + 1000) this.nextBeat = null;
    this.lastSongMs = songMs;
    if (!playing) return;
    const context = (this.context ??= new AudioContext());
    if (context.state === "suspended") void context.resume();
    this.nextBeat ??= Math.ceil(beatAt(timing, songMs) - 1e-6);
    while (true) {
      const beatMs = timeOfBeat(timing, this.nextBeat);
      const aheadMs = (beatMs - songMs) / rate;
      if (aheadMs > LOOKAHEAD_MS) break;
      if (aheadMs >= -10) this.click(context, context.currentTime + Math.max(aheadMs, 0) / 1000, this.isOne(this.nextBeat, countsPerCycle));
      this.nextBeat += 1;
    }
  }

  private isOne(beat: number, countsPerCycle: number): boolean {
    return ((beat % countsPerCycle) + countsPerCycle) % countsPerCycle === 0;
  }

  private click(context: AudioContext, at: number, accent: boolean): void {
    const osc = context.createOscillator();
    const gain = context.createGain();
    osc.frequency.value = accent ? 1760 : 1100;
    gain.gain.setValueAtTime(0.0001, at);
    gain.gain.exponentialRampToValueAtTime(accent ? 0.5 : 0.3, at + 0.002);
    gain.gain.exponentialRampToValueAtTime(0.0001, at + 0.05);
    osc.connect(gain).connect(context.destination);
    osc.start(at);
    osc.stop(at + 0.06);
  }

  stop(): void {
    this.nextBeat = null;
  }

  close(): void {
    void this.context?.close();
    this.context = null;
  }
}
