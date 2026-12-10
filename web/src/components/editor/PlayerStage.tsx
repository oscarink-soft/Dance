"use client";

/*
 * La columna del reproductor: el video (siempre visible, como pide YouTube), los controles, la
 * cuenta que sigue a la canción y, en los pasos, la vista previa animada.
 */
import { useEffect, useMemo, useRef } from "react";
import { Icon } from "@/components/Icon";
import { FloorView } from "@/components/floor/FloorView";
import type { Draft } from "@/lib/choreography/draft";
import { Footwork } from "@/lib/choreography/floor";
import { beatAt, bpmAt, countAt } from "@/lib/choreography/timing";
import { formatBpm, formatMs } from "@/lib/format/time";
import { useSongTime, usePlayerState } from "@/lib/player/usePlayer";
import { RATES, type Player } from "@/lib/player/types";

interface Props {
  player: Player;
  draft: Draft;
  showPreview: boolean;
}

export function PlayerStage({ player, draft, showPreview }: Props) {
  const host = useRef<HTMLDivElement>(null);
  const state = usePlayerState(player);

  useEffect(() => {
    if (host.current) player.mount(host.current);
  }, [player]);

  const playing = state.status === "playing";
  const usable = state.status !== "empty" && state.status !== "error" && state.status !== "loading";

  return (
    <div className="stage">
      <div className="video-frame">
        <div ref={host} className="player-host" data-testid="player" />
        {state.status === "empty" && (
          <div className="video-empty">
            <span className="icon-square">
              <Icon name="music" />
            </span>
            <p>Aquí aparece el video de la canción.</p>
          </div>
        )}
      </div>
      <div className="transport">
        <button
          type="button"
          className="icon-button icon-button-strong"
          disabled={!usable}
          onClick={() => (playing ? player.pause() : player.play())}
          aria-label={playing ? "Pausa" : "Reproducir"}
        >
          <Icon name={playing ? "pause" : "play"} />
        </button>
        <button type="button" className="button button-small" disabled={!usable} onClick={() => player.seek(Math.max(0, player.currentMs() - 5000))} aria-label="Regresar 5 segundos">
          −5 s
        </button>
        <Clock player={player} durationMs={state.durationMs} />
        <div className="segmented rates" role="group" aria-label="Velocidad">
          {RATES.map((rate) => (
            <button key={rate} type="button" aria-pressed={state.rate === rate} onClick={() => player.setRate(rate)} disabled={!usable}>
              {rate === 1 ? "1×" : `${String(rate).replace("0.", ".")}×`}
            </button>
          ))}
        </div>
      </div>
      <Seek player={player} durationMs={state.durationMs} disabled={!usable} />
      <CountPanel player={player} draft={draft} showPreview={showPreview} />
    </div>
  );
}

function Clock({ player, durationMs }: { player: Player; durationMs: number | null }) {
  const ms = useSongTime(player);
  return (
    <p className="clock" aria-live="off">
      <span className="clock-now">{formatMs(ms)}</span>
      {durationMs !== null && <span className="muted"> / {formatMs(durationMs, false)}</span>}
    </p>
  );
}

function Seek({ player, durationMs, disabled }: { player: Player; durationMs: number | null; disabled: boolean }) {
  const ms = useSongTime(player);
  return (
    <input
      className="seek"
      type="range"
      min={0}
      max={durationMs ?? 1}
      step={100}
      value={Math.min(ms, durationMs ?? 0)}
      disabled={disabled || durationMs === null}
      onChange={(e) => player.seek(Number(e.target.value))}
      aria-label="Posición en la canción"
    />
  );
}

function CountPanel({ player, draft, showPreview }: Props) {
  const ms = useSongTime(player);
  const timing = draft.song?.timing ?? null;
  const counts = draft.countsPerCycle;
  const footwork = useMemo(() => {
    try {
      return new Footwork(draft.floor, counts);
    } catch {
      return null;
    }
  }, [draft.floor, counts]);

  if (!timing) {
    return (
      <div className="count-panel is-empty">
        <span className="icon-square">
          <Icon name="metronome" />
        </span>
        <p className="muted small">La cuenta aparece cuando marques el tiempo de la canción.</p>
      </div>
    );
  }
  const beat = beatAt(timing, ms);
  const count = countAt(timing, ms, counts);
  const fraction = beat - Math.floor(beat + 1e-6);
  const beforeFirst = beat < 0;
  return (
    <div className={`count-panel ${showPreview ? "with-preview" : ""}`}>
      <div className="count-side">
        <p className={`count-number ${fraction < 0.18 ? "is-beat" : ""} ${count === 1 ? "is-one" : ""}`} data-testid="count">
          {count}
        </p>
        <p className="count-meta">
          <span>{formatBpm(bpmAt(timing, ms))} bpm</span>
          <span className="muted">{beforeFirst ? "entrada" : `vuelta ${Math.floor(beat / counts) + 1}`}</span>
        </p>
      </div>
      {showPreview && footwork ? (
        <div className="preview">
          <FloorView footwork={footwork} beat={beat} label="Vista previa de los pasos con la canción" />
        </div>
      ) : (
        <ol className="beat-strip" aria-hidden>
          {Array.from({ length: counts }, (_, i) => i + 1).map((n) => (
            <li key={n} className={`${n === count && !beforeFirst ? "is-now" : ""} ${n === 1 ? "is-one" : ""}`}>
              {n}
            </li>
          ))}
        </ol>
      )}
    </div>
  );
}
