"use client";

import { useEffect, useMemo, useRef, useState } from "react";
import { Icon, IconSquare } from "@/components/Icon";
import { draftToLesson, type Draft, type DraftSong } from "@/lib/choreography/draft";
import { fitTaps, MIN_TAPS, type TapFit } from "@/lib/choreography/tapTempo";
import { beatAt, bpmAt, timeOfBeat } from "@/lib/choreography/timing";
import type { SongTimingJson } from "@/lib/choreography/types";
import { BPM_MAX, BPM_MIN, MAX_TEMPO_CHANGES, SONG_MAX_MS, validateLesson } from "@/lib/choreography/validate";
import { Metronome } from "@/lib/audio/metronome";
import { formatBpm, formatMs } from "@/lib/format/time";
import { usePlayerState } from "@/lib/player/usePlayer";
import type { Player } from "@/lib/player/types";
import { TimeField } from "./TimeField";

interface Props {
  draft: Draft;
  setDraft: (update: (d: Draft) => Draft) => void;
  player: Player;
  onNext: () => void;
}

type TapMode = "one" | "beat";

export function TimingStep({ draft, setDraft, player, onNext }: Props) {
  const state = usePlayerState(player);
  const [mode, setMode] = useState<TapMode>("one");
  const [taps, setTaps] = useState<number[]>([]);
  const [clicking, setClicking] = useState(false);
  const counts = draft.countsPerCycle;
  const song = draft.song;
  const timing = song?.timing ?? null;
  const fit = useMemo<TapFit | null>(() => (taps.length ? fitTaps(taps, mode === "one" ? counts : 1) : null), [taps, mode, counts]);
  const playing = state.status === "playing";

  const updateSong = (update: (s: DraftSong) => DraftSong) => setDraft((d) => (d.song ? { ...d, song: update(d.song) } : d));
  const updateTiming = (update: (t: SongTimingJson) => SongTimingJson) =>
    updateSong((s) => (s.timing ? { ...s, timing: update(s.timing) } : s));

  // Toque: el instante de la canción en que llegó la tecla o el clic.
  const tapRef = useRef<() => void>(() => {});
  useEffect(() => {
    tapRef.current = () => {
      if (player.snapshot().status !== "playing") return;
      setTaps((list) => [...list, player.currentMs()]);
    };
  });

  useEffect(() => {
    const isTyping = (target: EventTarget | null) =>
      target instanceof HTMLElement && (target.tagName === "INPUT" || target.tagName === "TEXTAREA" || target.isContentEditable);
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.code !== "Space" || isTyping(event.target)) return;
      event.preventDefault();
      if (!event.repeat) tapRef.current();
    };
    const onKeyUp = (event: KeyboardEvent) => {
      if (event.code === "Space" && !isTyping(event.target)) event.preventDefault();
    };
    window.addEventListener("keydown", onKeyDown, true);
    window.addEventListener("keyup", onKeyUp, true);
    return () => {
      window.removeEventListener("keydown", onKeyDown, true);
      window.removeEventListener("keyup", onKeyUp, true);
    };
  }, []);

  // Metrónomo: clic en cada tiempo marcado, programado con Web Audio.
  useEffect(() => {
    if (!clicking || !timing) return;
    const metronome = new Metronome();
    let frame = 0;
    const tick = () => {
      const snap = player.snapshot();
      metronome.tick(player.currentMs(), snap.status === "playing", snap.rate, timing, counts);
      frame = requestAnimationFrame(tick);
    };
    frame = requestAnimationFrame(tick);
    return () => {
      cancelAnimationFrame(frame);
      metronome.close();
    };
  }, [clicking, timing, counts, player]);

  function applyFit() {
    if (fit?.kind !== "fit") return;
    updateSong((s) => {
      const cycleMs = (60_000 * counts) / fit.bpm;
      const keepStart = s.timing !== null && s.startMs <= fit.firstOneMs;
      const segments = (s.timing?.segments ?? []).filter((seg) => seg.fromMs > fit.firstOneMs);
      return {
        ...s,
        startMs: keepStart ? s.startMs : Math.max(0, Math.round(fit.firstOneMs - cycleMs)),
        timing: { bpm: fit.bpm, firstOneMs: fit.firstOneMs, segments },
      };
    });
    setTaps([]);
  }

  function addChange() {
    if (!timing || !song) return;
    const now = player.currentMs();
    const fromMs = Math.round(timeOfBeat(timing, Math.round(beatAt(timing, now))));
    const segments = [...(timing.segments ?? [])];
    if (fromMs <= timing.firstOneMs || segments.some((s) => Math.abs(s.fromMs - fromMs) < 1)) return;
    segments.push({ fromMs, bpm: bpmAt(timing, now) });
    segments.sort((a, b) => a.fromMs - b.fromMs);
    updateTiming((t) => ({ ...t, segments }));
  }

  const songProblems = useMemo(() => {
    if (!song?.timing || song.endMs === null) return [];
    return validateLesson(draftToLesson(draft)).filter((m) => m.startsWith("song") || m.startsWith("bpm"));
  }, [draft, song]);

  if (!song) {
    return (
      <div className="step">
        <div className="notice">
          <IconSquare name="info" />
          <p>Primero elige la canción.</p>
        </div>
      </div>
    );
  }

  const segments = timing?.segments ?? [];
  return (
    <div className="step">
      <div className="step-head">
        <h2>Marca el tiempo</h2>
        <p className="muted">
          Dale play y toca la barra espaciadora (o el botón) cada vez que la canción llegue al <strong>1</strong>. Con {MIN_TAPS} toques ya se
          calcula; con 8 o más queda mejor. A 0.75× es más fácil.
        </p>
      </div>

      <div className="chips" role="group" aria-label="Qué vas a tocar">
        <button type="button" className="chip" aria-pressed={mode === "one"} onClick={() => setMode("one")}>
          Toco cada 1
        </button>
        <button type="button" className="chip" aria-pressed={mode === "beat"} onClick={() => setMode("beat")}>
          Toco cada tiempo (empiezo en un 1)
        </button>
      </div>

      <button
        type="button"
        className={`tap-pad ${playing ? "" : "is-waiting"}`}
        onPointerDown={(e) => {
          e.preventDefault();
          tapRef.current();
        }}
        onKeyDown={(e) => e.key === "Enter" && tapRef.current()}
        data-testid="tap-pad"
      >
        <span className="icon-square">
          <Icon name="tap" />
        </span>
        <span className="tap-pad-text">{playing ? (mode === "one" ? "Toca aquí en cada 1" : "Toca aquí en cada tiempo") : "Dale play para empezar a tocar"}</span>
        <span className="tap-pad-count">
          {taps.length} {taps.length === 1 ? "toque" : "toques"}
        </span>
      </button>

      {fit && <FitResult fit={fit} onApply={applyFit} onClear={() => setTaps([])} />}

      {timing && (
        <section className="tune" aria-labelledby="tune-title">
          <h3 id="tune-title">Afinar</h3>
          <p className="muted small">Prende el clic y escucha con la canción: si el clic suena antes del golpe, súmale al primer 1; si suena después, réstale.</p>
          <div className="tune-grid">
            <div className="field">
              <span className="field-label" id="bpm-label">
                Tempo (bpm)
              </span>
              <div className="stepper">
                <button type="button" className="button button-small" onClick={() => updateTiming((t) => ({ ...t, bpm: clampBpm(t.bpm - 0.1) }))}>
                  −0.1
                </button>
                <input
                  className="input input-bpm"
                  aria-labelledby="bpm-label"
                  type="number"
                  step={0.01}
                  min={BPM_MIN}
                  max={BPM_MAX}
                  value={timing.bpm}
                  onChange={(e) => Number.isFinite(e.target.valueAsNumber) && updateTiming((t) => ({ ...t, bpm: clampBpm(e.target.valueAsNumber) }))}
                />
                <button type="button" className="button button-small" onClick={() => updateTiming((t) => ({ ...t, bpm: clampBpm(t.bpm + 0.1) }))}>
                  +0.1
                </button>
              </div>
            </div>
            <div className="field">
              <label className="field-label" htmlFor="first-one">
                Primer 1
              </label>
              <div className="stepper">
                <button type="button" className="button button-small" onClick={() => updateTiming((t) => ({ ...t, firstOneMs: Math.max(0, t.firstOneMs - 10) }))}>
                  −10 ms
                </button>
                <TimeField id="first-one" label="Primer 1" value={timing.firstOneMs} onChange={(ms) => updateTiming((t) => ({ ...t, firstOneMs: ms }))} />
                <button type="button" className="button button-small" onClick={() => updateTiming((t) => ({ ...t, firstOneMs: t.firstOneMs + 10 }))}>
                  +10 ms
                </button>
              </div>
            </div>
          </div>
          <div className="tune-actions">
            <label className="toggle">
              <input type="checkbox" checked={clicking} onChange={(e) => setClicking(e.target.checked)} />
              <span className="icon-square">
                <Icon name="metronome" />
              </span>
              Clic en cada tiempo
            </label>
            <button type="button" className="button button-small" onClick={() => player.seek(Math.max(0, timing.firstOneMs - (60_000 * 4) / timing.bpm))}>
              Ir al primer 1
            </button>
          </div>
        </section>
      )}

      <section className="section-range" aria-labelledby="range-title">
        <h3 id="range-title">Tramo que se baila</h3>
        <p className="muted small">La app empieza aquí, con la cuenta de entrada antes del primer 1, y repite hasta el final del tramo.</p>
        <div className="range-grid">
          <div className="field">
            <label className="field-label" htmlFor="start">
              Empieza
            </label>
            <div className="stepper">
              <TimeField id="start" label="Empieza" value={song.startMs} onChange={(ms) => updateSong((s) => ({ ...s, startMs: ms }))} />
              <button type="button" className="button button-small" onClick={() => updateSong((s) => ({ ...s, startMs: Math.round(player.currentMs()) }))}>
                Aquí
              </button>
            </div>
          </div>
          <div className="field">
            <label className="field-label" htmlFor="end">
              Termina
            </label>
            <div className="stepper">
              <TimeField id="end" label="Termina" value={song.endMs} onChange={(ms) => updateSong((s) => ({ ...s, endMs: Math.min(ms, SONG_MAX_MS) }))} />
              <button type="button" className="button button-small" onClick={() => updateSong((s) => ({ ...s, endMs: Math.round(player.currentMs()) }))}>
                Aquí
              </button>
            </div>
          </div>
        </div>
      </section>

      {timing && (
        <section aria-labelledby="changes-title">
          <h3 id="changes-title">Cambios de tempo</h3>
          <p className="muted small">Si la canción acelera o frena, agrega un cambio en ese momento; la cuenta sigue sin saltarse tiempos.</p>
          {segments.length > 0 && (
            <ul className="changes">
              {segments.map((seg, index) => (
                <li key={seg.fromMs} className="change">
                  <span className="change-at">desde {formatMs(seg.fromMs)}</span>
                  <input
                    className="input input-bpm"
                    type="number"
                    step={0.01}
                    min={BPM_MIN}
                    max={BPM_MAX}
                    aria-label={`Tempo desde ${formatMs(seg.fromMs)}`}
                    value={seg.bpm}
                    onChange={(e) =>
                      Number.isFinite(e.target.valueAsNumber) &&
                      updateTiming((t) => ({
                        ...t,
                        segments: (t.segments ?? []).map((s, i) => (i === index ? { ...s, bpm: clampBpm(e.target.valueAsNumber) } : s)),
                      }))
                    }
                  />
                  <span className="muted small">bpm</span>
                  <button
                    type="button"
                    className="icon-button"
                    aria-label={`Quitar el cambio de ${formatMs(seg.fromMs)}`}
                    onClick={() => updateTiming((t) => ({ ...t, segments: (t.segments ?? []).filter((_, i) => i !== index) }))}
                  >
                    <Icon name="trash" />
                  </button>
                </li>
              ))}
            </ul>
          )}
          <button type="button" className="button button-small" onClick={addChange} disabled={segments.length >= MAX_TEMPO_CHANGES}>
            <span className="icon-square">
              <Icon name="plus" />
            </span>
            Agregar un cambio en el momento actual
          </button>
        </section>
      )}

      {songProblems.length > 0 && (
        <div className="notice notice-error" role="alert">
          <IconSquare name="warning" />
          <p>{songProblems[0]}</p>
        </div>
      )}

      <div className="step-actions">
        <button type="button" className="button button-primary" disabled={!timing || song.endMs === null} onClick={onNext}>
          Siguiente: los pasos
        </button>
      </div>
    </div>
  );
}

function clampBpm(bpm: number): number {
  return Math.round(Math.min(BPM_MAX, Math.max(BPM_MIN, bpm)) * 100) / 100;
}

function FitResult({ fit, onApply, onClear }: { fit: TapFit; onApply: () => void; onClear: () => void }) {
  if (fit.kind === "fit") {
    return (
      <div className="notice notice-ok fit" data-testid="fit">
        <IconSquare name="check" />
        <div className="fit-body">
          <p>
            <strong>{formatBpm(fit.bpm)} bpm</strong> · primer 1 en <strong>{formatMs(fit.firstOneMs)}</strong>
          </p>
          <p className="muted small">
            Tus toques variaron ±{fit.spreadMs} ms{fit.discarded > 0 ? `; se descartaron ${fit.discarded} que se fueron lejos` : ""}. Puedes seguir tocando para afinarlo.
          </p>
          <div className="fit-actions">
            <button type="button" className="button button-small button-accent" onClick={onApply}>
              Usar este tiempo
            </button>
            <button type="button" className="button button-small button-quiet" onClick={onClear}>
              Borrar toques
            </button>
          </div>
        </div>
      </div>
    );
  }
  const text =
    fit.kind === "few"
      ? `Sigue tocando: van ${fit.used} de ${MIN_TAPS}.`
      : fit.kind === "uneven"
        ? `Los toques variaron ±${fit.spreadMs} ms. Bórralos y vuelve a intentar, quizá a 0.75×.`
        : `Sale ${formatBpm(fit.bpm)} bpm, fuera de ${BPM_MIN}–${BPM_MAX}. ¿Tocaste en cada 1 o en cada tiempo?`;
  return (
    <div className={`notice ${fit.kind === "few" ? "" : "notice-error"} fit`} data-testid="fit">
      <IconSquare name={fit.kind === "few" ? "tap" : "warning"} />
      <div className="fit-body">
        <p>{text}</p>
        {fit.kind !== "few" && (
          <div className="fit-actions">
            <button type="button" className="button button-small" onClick={onClear}>
              Borrar toques
            </button>
          </div>
        )}
      </div>
    </div>
  );
}
