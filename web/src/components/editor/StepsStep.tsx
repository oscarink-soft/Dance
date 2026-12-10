"use client";

import { useMemo, useState } from "react";
import { IconSquare } from "@/components/Icon";
import { FloorEditor } from "@/components/floor/FloorEditor";
import type { Draft } from "@/lib/choreography/draft";
import { closeCycle, openFeet, setFoot } from "@/lib/choreography/editFloor";
import { Footwork, stepText } from "@/lib/choreography/floor";
import { cloneFloor, TEMPLATES } from "@/lib/choreography/templates";
import type { FloorJson, FootName } from "@/lib/choreography/types";

interface Props {
  draft: Draft;
  setDraft: (update: (d: Draft) => Draft) => void;
  onNext: () => void;
}

const FOOT_WORD: Record<FootName, string> = { left: "izquierdo", right: "derecho" };

export function StepsStep({ draft, setDraft, onNext }: Props) {
  const [selected, setSelected] = useState(1);
  const counts = draft.countsPerCycle;
  const floor = draft.floor;
  const setFloor = (next: FloorJson) => setDraft((d) => (d.floor === next ? d : { ...d, floor: next }));
  const step = floor.steps.find((s) => s.count === selected) ?? null;
  const summaries = useMemo(() => new Footwork(floor, counts).summaries, [floor, counts]);
  const open = openFeet(floor);
  const summary = summaries.find((s) => s.count === selected);

  function changeFoot(foot: FootName | null) {
    // Un plan necesita al menos un paso.
    if (foot === null && floor.steps.length === 1 && step) return;
    setFloor(setFoot(floor, selected, foot));
  }

  return (
    <div className="step">
      <div className="step-head">
        <h2>Los pasos</h2>
        <p className="muted">
          Elige un tiempo, el pie que pisa y haz clic en el piso donde cae. Cada cuadro mide 20 cm; las líneas finas, 5 cm. Las flechas del teclado
          mueven el pie 5 cm.
        </p>
      </div>

      <div className="templates">
        <span className="field-label">Empezar con</span>
        <div className="chips">
          {TEMPLATES.map((t) => (
            <button
              key={t.id}
              type="button"
              className="chip"
              title={t.description}
              aria-pressed={JSON.stringify(t.floor) === JSON.stringify(floor)}
              onClick={() => setFloor(cloneFloor(t.floor))}
            >
              {t.name}
            </button>
          ))}
        </div>
      </div>

      <div className="steps-controls">
        <div className="count-strip" role="group" aria-label="Tiempos de la cuenta">
          {Array.from({ length: counts }, (_, i) => i + 1).map((count) => {
            const s = floor.steps.find((x) => x.count === count);
            return (
              <button
                key={count}
                type="button"
                className={`count-cell ${count === selected ? "is-selected" : ""}`}
                aria-pressed={count === selected}
                aria-label={`Tiempo ${count}${s ? `, pie ${FOOT_WORD[s.foot]}` : ", sin paso"}`}
                onClick={() => setSelected(count)}
              >
                <span className="count-cell-number">{count}</span>
                <span className={`foot-tag ${s ? `foot-${s.foot}` : "foot-none"}`}>{s ? (s.foot === "left" ? "I" : "D") : "–"}</span>
              </button>
            );
          })}
        </div>
        <div className="selected-step">
          <h3>Tiempo {selected}</h3>
          <div className="segmented foot-choice" role="group" aria-label={`Pie del tiempo ${selected}`}>
            <button type="button" aria-pressed={step === null} onClick={() => changeFoot(null)}>
              Sin paso
            </button>
            <button type="button" aria-pressed={step?.foot === "left"} onClick={() => changeFoot("left")}>
              <span className="foot-tag foot-left">I</span> Izquierdo
            </button>
            <button type="button" aria-pressed={step?.foot === "right"} onClick={() => changeFoot("right")}>
              <span className="foot-tag foot-right">D</span> Derecho
            </button>
          </div>
          <p className="selected-text">{summary ? stepText(summary) : "Nadie pisa en este tiempo: el peso se queda donde estaba."}</p>
        </div>
      </div>

      {open.length > 0 && (
        <div className="notice notice-error" role="alert">
          <IconSquare name="warning" />
          <div className="notice-body">
            <p>
              {open.map((o) => `El pie ${FOOT_WORD[o.foot]}`).join(" y ")} no vuelve a su lugar al terminar la cuenta, así que el paso no se puede
              repetir.
            </p>
            <button type="button" className="button button-small" onClick={() => setFloor(closeCycle(floor))}>
              Que vuelva en su último paso
            </button>
          </div>
        </div>
      )}

      <div className="steps-layout">
        <div className="steps-floor">
          <FloorEditor floor={floor} countsPerCycle={counts} selected={selected} onChange={setFloor} onSelect={setSelected} />
        </div>
        <section className="steps-words" aria-labelledby="words-title">
          <h3 id="words-title">Los pasos en palabras</h3>
          <ol className="words">
            {summaries.map((s) => (
              <li key={s.count} className={s.count === selected ? "is-selected" : ""}>
                <button type="button" onClick={() => setSelected(s.count)}>
                  <span className={`foot-tag foot-${s.foot}`}>{s.count}</span>
                  {stepText(s)}
                </button>
              </li>
            ))}
          </ol>
        </section>
      </div>

      <div className="step-actions">
        <button type="button" className="button button-primary" disabled={open.length > 0} onClick={onNext}>
          Siguiente: publicar
        </button>
      </div>
    </div>
  );
}
