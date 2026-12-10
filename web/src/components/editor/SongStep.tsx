"use client";

import { useEffect, useState } from "react";
import { IconSquare } from "@/components/Icon";
import { STYLES, type Draft } from "@/lib/choreography/draft";
import { playerErrorText, youtubeId } from "@/lib/choreography/youtube";
import type { CommunityApi, SongMarking } from "@/lib/community/api";
import { formatBpm, formatMs } from "@/lib/format/time";
import { usePlayerState } from "@/lib/player/usePlayer";
import type { Player } from "@/lib/player/types";

interface Props {
  draft: Draft;
  setDraft: (update: (d: Draft) => Draft) => void;
  player: Player;
  api: CommunityApi;
  onNext: () => void;
}

export function SongStep({ draft, setDraft, player, api, onNext }: Props) {
  const state = usePlayerState(player);
  const [link, setLink] = useState(draft.song ? `https://youtu.be/${draft.song.youtube}` : "");
  const [linkError, setLinkError] = useState<string | null>(null);
  const [markings, setMarkings] = useState<SongMarking[]>([]);
  const videoId = draft.song?.youtube ?? null;

  useEffect(() => {
    let active = true;
    if (videoId) void api.markingsFor(videoId).then((list) => active && setMarkings(list));
    return () => {
      active = false;
    };
  }, [api, videoId]);

  function load() {
    const id = youtubeId(link);
    if (!id) {
      setLinkError("No es un enlace de un video de YouTube. Cópialo desde el botón Compartir del video.");
      return;
    }
    setLinkError(null);
    setMarkings([]);
    if (id !== draft.song?.youtube) {
      setDraft((d) => ({ ...d, song: { youtube: id, startMs: 0, endMs: null, timing: null } }));
    }
    player.load(id, 0);
  }

  function applyMarking(marking: SongMarking) {
    setDraft((d) => ({
      ...d,
      song: d.song && { ...d.song, startMs: marking.startMs, endMs: marking.endMs, timing: structuredClone(marking.timing) },
    }));
    player.seek(marking.startMs);
  }

  const loaded = state.videoId !== null && state.videoId === videoId;
  return (
    <div className="step">
      <div className="step-head">
        <h2>La canción</h2>
        <p className="muted">Pega el enlace de YouTube de la canción sobre la que vas a bailar.</p>
      </div>
      <form
        className="link-row"
        onSubmit={(e) => {
          e.preventDefault();
          load();
        }}
      >
        <label className="visually-hidden" htmlFor="song-link">
          Enlace de YouTube
        </label>
        <input
          id="song-link"
          className="input"
          value={link}
          onChange={(e) => setLink(e.target.value)}
          placeholder="https://youtu.be/…"
          autoComplete="off"
          spellCheck={false}
        />
        <button type="submit" className="button button-primary">
          Cargar
        </button>
      </form>
      {linkError && (
        <div className="notice notice-error" role="alert">
          <IconSquare name="warning" />
          <p>{linkError}</p>
        </div>
      )}
      {loaded && state.status === "error" && (
        <div className="notice notice-error" role="alert">
          <IconSquare name="warning" />
          <p>{playerErrorText(state.errorCode ?? 0)}</p>
        </div>
      )}
      {loaded && state.status !== "error" && state.status !== "loading" && (
        <div className="notice notice-ok">
          <IconSquare name="check" />
          <div>
            <p>
              <strong>{state.title ?? "Video listo"}</strong>
            </p>
            <p className="muted small">Se puede reproducir aquí y en la app.{state.durationMs ? ` Dura ${formatMs(state.durationMs, false)}.` : ""}</p>
          </div>
        </div>
      )}
      {loaded && markings.length > 0 && (
        <section className="markings" aria-labelledby="markings-title">
          <h3 id="markings-title">Ya marcaron el tiempo de esta canción</h3>
          <p className="muted small">Úsalo tal cual o como punto de partida; después lo puedes afinar.</p>
          <ul className="marking-list">
            {markings.map((m) => (
              <li key={m.shortId} className="marking">
                <div>
                  <p className="marking-title">{m.title}</p>
                  <p className="muted small">
                    de @{m.author} · {formatBpm(m.timing.bpm)} bpm · primer 1 en {formatMs(m.timing.firstOneMs)}
                    {m.timing.segments?.length ? ` · ${m.timing.segments.length} cambio${m.timing.segments.length > 1 ? "s" : ""} de tempo` : ""}
                  </p>
                </div>
                <button type="button" className="button button-small" onClick={() => applyMarking(m)}>
                  Usar este tiempo
                </button>
              </li>
            ))}
          </ul>
        </section>
      )}
      <fieldset className="field">
        <legend className="field-label">Estilo</legend>
        <div className="chips">
          {STYLES.map((style) => (
            <button
              key={style.id}
              type="button"
              className="chip"
              aria-pressed={draft.style === style.id}
              onClick={() => setDraft((d) => ({ ...d, style: style.id }))}
            >
              {style.name}
            </button>
          ))}
        </div>
      </fieldset>
      <div className="step-actions">
        <button type="button" className="button button-primary" disabled={!loaded || state.status === "error"} onClick={onNext}>
          Siguiente: marcar el tiempo
        </button>
      </div>
    </div>
  );
}
