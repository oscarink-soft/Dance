"use client";

/*
 * Editor de coreografías en tres pasos (más publicar): la canción, el tiempo y los pasos. El
 * reproductor queda siempre a la vista con la cuenta; en los pasos, también la vista previa.
 */
import { useEffect, useMemo, useState } from "react";
import { Icon } from "@/components/Icon";
import { openFeet } from "@/lib/choreography/editFloor";
import { SONG_MAX_MS } from "@/lib/choreography/validate";
import { communityApi } from "@/lib/community/api";
import { usePlayer, usePlayerState } from "@/lib/player/usePlayer";
import { PlayerStage } from "./PlayerStage";
import { PublishStep, type EditorTab } from "./PublishStep";
import { SongStep } from "./SongStep";
import { StepsStep } from "./StepsStep";
import { TimingStep } from "./TimingStep";
import { useDraft, type SaveState } from "./useDraft";

const TABS: { id: EditorTab; label: string }[] = [
  { id: "song", label: "Canción" },
  { id: "timing", label: "Tiempo" },
  { id: "steps", label: "Pasos" },
  { id: "publish", label: "Publicar" },
];

const SAVE_TEXT: Record<SaveState, string> = {
  idle: "",
  saving: "Guardando…",
  saved: "Guardado en este navegador",
  unavailable: "No se pudo guardar en este navegador",
};

export function Editor({ initialTab = "song" }: { initialTab?: EditorTab }) {
  const { draft, setDraft, reset, saveState } = useDraft();
  const player = usePlayer();
  const playerState = usePlayerState(player);
  const api = useMemo(() => communityApi(), []);
  const [tab, setTab] = useState<EditorTab>(initialTab);
  const [loadedSong, setLoadedSong] = useState(false);

  // Al abrir con un borrador guardado, carga su canción en el reproductor.
  useEffect(() => {
    if (!draft || loadedSong) return;
    // eslint-disable-next-line react-hooks/set-state-in-effect
    setLoadedSong(true);
    if (draft.song) player.load(draft.song.youtube, draft.song.startMs);
  }, [draft, loadedSong, player]);

  // El final del tramo, mientras no se elija otro, es el final del video.
  useEffect(() => {
    const duration = playerState.durationMs;
    if (duration && draft?.song && draft.song.endMs === null && playerState.videoId === draft.song.youtube) {
      setDraft((d) => (d.song && d.song.endMs === null ? { ...d, song: { ...d.song, endMs: Math.min(duration, SONG_MAX_MS) } } : d));
    }
  }, [playerState.durationMs, playerState.videoId, draft?.song, setDraft]);

  if (!draft) {
    return <p className="muted">Abriendo el editor…</p>;
  }

  const done: Record<EditorTab, boolean> = {
    song: draft.song !== null && !(playerState.videoId === draft.song.youtube && playerState.status === "error"),
    timing: draft.song?.timing != null && draft.song.endMs !== null,
    steps: draft.song?.timing != null && openFeet(draft.floor).length === 0,
    publish: false,
  };

  return (
    <div className="editor">
      <div className="editor-head">
        <div>
          <p className="eyebrow">Nueva coreografía</p>
          <h1>{draft.title.trim() || "Sin título"}</h1>
        </div>
        <div className="editor-head-side">
          <span className="save-state" aria-live="polite">
            {SAVE_TEXT[saveState]}
          </span>
          <button
            type="button"
            className="button button-small button-quiet"
            onClick={() => {
              if (window.confirm("¿Empezar de nuevo? Se borra el borrador de este navegador.")) {
                reset();
                player.pause();
                setTab("song");
              }
            }}
          >
            <span className="icon-square">
              <Icon name="undo" />
            </span>
            Empezar de nuevo
          </button>
        </div>
      </div>

      <div className="editor-body">
        <aside className="editor-stage" aria-label="Canción y cuenta">
          <PlayerStage player={player} draft={draft} showPreview={tab === "steps" || tab === "publish"} />
        </aside>
        <div className="editor-work">
          <nav className="editor-tabs" aria-label="Pasos del editor">
            <ol>
              {TABS.map((t, index) => (
                <li key={t.id}>
                  <button
                    type="button"
                    className={`editor-tab ${tab === t.id ? "is-active" : ""} ${done[t.id] ? "is-done" : ""}`}
                    aria-current={tab === t.id ? "step" : undefined}
                    onClick={() => setTab(t.id)}
                  >
                    <span className="tab-number">{done[t.id] && tab !== t.id ? <Icon name="check" /> : index + 1}</span>
                    {t.label}
                  </button>
                </li>
              ))}
            </ol>
          </nav>
          <div className="editor-panel">
            {tab === "song" && <SongStep draft={draft} setDraft={setDraft} player={player} api={api} onNext={() => setTab("timing")} />}
            {tab === "timing" && <TimingStep draft={draft} setDraft={setDraft} player={player} onNext={() => setTab("steps")} />}
            {tab === "steps" && <StepsStep draft={draft} setDraft={setDraft} onNext={() => setTab("publish")} />}
            {tab === "publish" && <PublishStep draft={draft} setDraft={setDraft} api={api} goTo={setTab} />}
          </div>
        </div>
      </div>
    </div>
  );
}
