"use client";

import { useMemo } from "react";
import { IconSquare } from "@/components/Icon";
import { DESCRIPTION_MAX, LEVELS, TITLE_MAX, draftProblems, draftToLesson, type Draft } from "@/lib/choreography/draft";
import { validateLesson } from "@/lib/choreography/validate";
import type { CommunityApi } from "@/lib/community/api";

export type EditorTab = "song" | "timing" | "steps" | "publish";

interface Props {
  draft: Draft;
  setDraft: (update: (d: Draft) => Draft) => void;
  api: CommunityApi;
  goTo: (tab: EditorTab) => void;
}

const TAB_NAME: Record<EditorTab, string> = { song: "Canción", timing: "Tiempo", steps: "Pasos", publish: "Publicar" };

/** A qué pestaña lleva un mensaje del validador. */
function tabFor(message: string): EditorTab {
  if (message.startsWith("song") || message.startsWith("bpm")) return "timing";
  if (message.startsWith("floor")) return "steps";
  return "publish";
}

export function PublishStep({ draft, setDraft, api, goTo }: Props) {
  const problems = useMemo(() => {
    const own = draftProblems(draft).map((p) => ({ tab: p.step as EditorTab, text: p.text }));
    if (own.some((p) => p.tab !== "publish")) return own;
    return [...own, ...validateLesson(draftToLesson(draft)).map((text) => ({ tab: tabFor(text), text }))];
  }, [draft]);

  return (
    <div className="step">
      <div className="step-head">
        <h2>Publicar</h2>
        <p className="muted">Ponle nombre y nivel. Al publicar, cualquiera la puede ver, calificar y practicar en la app.</p>
      </div>
      <div className="field">
        <label htmlFor="title">Título</label>
        <input
          id="title"
          className="input"
          maxLength={TITLE_MAX}
          value={draft.title}
          placeholder="Básico con Cali Pachanguero"
          onChange={(e) => setDraft((d) => ({ ...d, title: e.target.value }))}
        />
        <span className="hint">
          {draft.title.trim().length} de {TITLE_MAX}
        </span>
      </div>
      <div className="field">
        <label htmlFor="description">Descripción (opcional)</label>
        <textarea
          id="description"
          className="textarea"
          maxLength={DESCRIPTION_MAX}
          value={draft.description}
          placeholder="Para quién es, en qué fijarse, de dónde salió el paso…"
          onChange={(e) => setDraft((d) => ({ ...d, description: e.target.value }))}
        />
      </div>
      <fieldset className="field">
        <legend className="field-label">Nivel</legend>
        <div className="chips">
          {LEVELS.map((level) => (
            <button key={level.id} type="button" className="chip" aria-pressed={draft.level === level.id} onClick={() => setDraft((d) => ({ ...d, level: level.id }))}>
              {level.name}
            </button>
          ))}
        </div>
      </fieldset>

      <section aria-labelledby="review-title" className="review">
        <h3 id="review-title">Revisión</h3>
        {problems.length === 0 ? (
          <div className="notice notice-ok">
            <IconSquare name="check" />
            <p>Todo en orden: la coreografía se puede publicar.</p>
          </div>
        ) : (
          <ul className="problems">
            {problems.map((p) => (
              <li key={p.text}>
                <span className="icon-square">!</span>
                <span>{p.text}</span>
                {p.tab !== "publish" && (
                  <button type="button" className="button button-small button-quiet" onClick={() => goTo(p.tab)}>
                    Ir a {TAB_NAME[p.tab]}
                  </button>
                )}
              </li>
            ))}
          </ul>
        )}
      </section>

      {!api.connected && (
        <div className="notice">
          <IconSquare name="info" />
          <p>El sitio todavía no está conectado a la comunidad: tu borrador se guarda en este navegador y podrás publicarlo cuando entres con tu cuenta.</p>
        </div>
      )}
      <div className="step-actions">
        <button type="button" className="button button-primary" disabled={problems.length > 0 || !api.connected}>
          Publicar coreografía
        </button>
      </div>
    </div>
  );
}
