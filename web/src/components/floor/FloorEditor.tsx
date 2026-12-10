"use client";

/*
 * Editor de pasos sobre el piso: cuadrícula de 20 cm (con guías de 5 cm, a las que se ajusta cada
 * posición). Se elige un tiempo y se hace clic (o se arrastra) donde cae el pie; las flechas lo
 * mueven 5 cm.
 */
import { useMemo, useRef, useState, type KeyboardEvent, type PointerEvent } from "react";
import { footBefore, nudgeTarget, setTarget } from "@/lib/choreography/editFloor";
import { Footwork } from "@/lib/choreography/floor";
import type { FloorJson, FootName, PointJson } from "@/lib/choreography/types";
import { Feet } from "./FloorView";
import { countsLabel, placeLabels, solePath } from "./geometry";

interface Props {
  floor: FloorJson;
  countsPerCycle: number;
  selected: number;
  onChange: (floor: FloorJson) => void;
  onSelect: (count: number) => void;
}

const CELL = 20;
const FONT = 7;

/** Medio lado del piso visible (cm): al menos 60 y crece de 20 en 20 si un pie se aleja. */
function extentFor(floor: FloorJson): number {
  const points = [floor.start.left, floor.start.right, ...floor.steps.flatMap((s) => (s.to ? [s.to] : []))];
  const far = Math.max(...points.map((p) => Math.max(Math.abs(p[0]), Math.abs(p[1]))));
  return Math.max(60, Math.ceil((far + 30) / CELL) * CELL);
}

export function FloorEditor({ floor, countsPerCycle, selected, onChange, onSelect }: Props) {
  const svgRef = useRef<SVGSVGElement>(null);
  // Mientras se arrastra, el piso no cambia de escala aunque el pie se aleje.
  const [frozenExtent, setFrozenExtent] = useState<number | null>(null);
  const dragging = frozenExtent !== null;
  const extent = frozenExtent ?? extentFor(floor);

  const footwork = useMemo(() => new Footwork(floor, countsPerCycle), [floor, countsPerCycle]);
  const labels = useMemo(() => placeLabels(footwork.marks, FONT, 2.5), [footwork]);
  const step = floor.steps.find((s) => s.count === selected) ?? null;

  // Pies justo antes del tiempo elegido y el peso que traen.
  const before = { left: footBefore(floor, selected, "left"), right: footBefore(floor, selected, "right") };
  const previousState = footwork.stateAt(selected - 2);
  const rowCenter = (floor.start.left[1] + floor.start.right[1]) / 2;
  const yOffset = rowCenter - CELL / 2;

  const lines = useMemo(() => {
    const fine: number[] = [];
    for (let v = -extent; v <= extent; v += 5) fine.push(v);
    const xs = fine.filter((v) => v % CELL === 0);
    const ys = fine.filter((v) => (((v - yOffset) % CELL) + CELL) % CELL === 0);
    return { fine, xs, ys };
  }, [extent, yOffset]);

  function toFloor(event: PointerEvent): PointJson | null {
    const svg = svgRef.current;
    const matrix = svg?.getScreenCTM();
    if (!svg || !matrix) return null;
    const point = new DOMPoint(event.clientX, event.clientY).matrixTransform(matrix.inverse());
    return [point.x, -point.y];
  }

  function place(event: PointerEvent) {
    const at = toFloor(event);
    if (at && step) onChange(setTarget(floor, selected, at));
  }

  function onPointerDown(event: PointerEvent<SVGSVGElement>) {
    if (!step || event.button !== 0) return;
    setFrozenExtent(extent);
    event.currentTarget.setPointerCapture(event.pointerId);
    place(event);
  }

  function onKeyDown(event: KeyboardEvent<SVGSVGElement>) {
    const moves: Record<string, [number, number]> = { ArrowUp: [0, 1], ArrowDown: [0, -1], ArrowLeft: [-1, 0], ArrowRight: [1, 0] };
    const move = moves[event.key];
    if (move && step) {
      event.preventDefault();
      onChange(nudgeTarget(floor, selected, move[0], move[1]));
    } else if (/^[1-9]$/.test(event.key) && Number(event.key) <= countsPerCycle) {
      onSelect(Number(event.key));
    }
  }

  const footName = (foot: FootName) => (foot === "left" ? "izquierdo" : "derecho");
  const description = step
    ? `Tiempo ${selected}: pie ${footName(step.foot)}. Haz clic donde cae o usa las flechas para moverlo 5 cm.`
    : `Tiempo ${selected}: sin paso. Elige un pie arriba para agregarlo.`;

  const target = step ? (step.to ?? before[step.foot]) : null;
  const origin = step ? before[step.foot] : null;
  const moved = step && origin && target && (origin[0] !== target[0] || origin[1] !== target[1]);

  return (
    <svg
      ref={svgRef}
      className={`floor floor-editor ${step ? "can-place" : ""}`}
      viewBox={`${-extent} ${-extent - 14} ${2 * extent} ${2 * extent + 14}`}
      tabIndex={0}
      role="application"
      aria-label={description}
      onPointerDown={onPointerDown}
      onPointerMove={(e) => dragging && place(e)}
      onPointerUp={() => setFrozenExtent(null)}
      onPointerCancel={() => setFrozenExtent(null)}
      onKeyDown={onKeyDown}
      data-testid="floor-editor"
    >
      <line className="floor-guide" x1={-extent * 0.4} x2={extent * 0.4} y1={-extent - 10} y2={-extent - 10} strokeWidth={1.6} />
      <text className="floor-guide-text" x={0} y={-extent - 3.5} fontSize={5.5} textAnchor="middle">
        Pantalla
      </text>
      <g className="floor-grid-fine" strokeWidth={0.25}>
        {lines.fine.map((v) => (
          <g key={v}>
            <line x1={v} x2={v} y1={-extent} y2={extent} />
            <line x1={-extent} x2={extent} y1={v} y2={v} />
          </g>
        ))}
      </g>
      <g className="floor-grid" strokeWidth={0.6}>
        {lines.xs.map((x) => (
          <line key={`x${x}`} x1={x} x2={x} y1={-extent} y2={extent} />
        ))}
        {lines.ys.map((y) => (
          <line key={`y${y}`} x1={-extent} x2={extent} y1={-y} y2={-y} />
        ))}
      </g>
      {footwork.marks.map((mark) => {
        const at = labels.get(mark)!;
        const current = step && mark.foot === step.foot && mark.counts.includes(selected);
        // El paso elegido se dibuja aparte (relleno, con su número); si su huella es solo de él, no se repite.
        if (current && mark.counts.length === 1) return null;
        return (
          <g key={`${mark.foot}${mark.counts.join()}`} className={`floor-mark floor-${mark.foot}`}>
            <path d={solePath(mark.foot, mark.at)} className="floor-mark-sole" strokeWidth={0.8} strokeDasharray="2 1.5" />
            <text
              x={at[0]}
              y={at[1]}
              fontSize={FONT}
              dominantBaseline="central"
              textAnchor="middle"
              className={`floor-mark-text ${current ? "is-current" : ""}`}
              onPointerDown={(e) => {
                e.stopPropagation();
                onSelect(mark.counts.includes(selected) ? mark.counts[(mark.counts.indexOf(selected) + 1) % mark.counts.length] : mark.counts[0]);
              }}
            >
              {countsLabel(mark.counts)}
            </text>
          </g>
        );
      })}
      <g className="floor-before">
        <Feet state={{ feet: before, weight: previousState.weight }} font={5} />
      </g>
      {step && origin && target && (
        <g className={`floor-target floor-${step.foot}`}>
          {moved && <line className="floor-path" x1={origin[0]} y1={-origin[1]} x2={target[0]} y2={-target[1]} strokeWidth={1} strokeDasharray="2 2" />}
          <path className="floor-target-sole" d={solePath(step.foot, target)} strokeWidth={1.2} />
          <text x={target[0]} y={-target[1]} fontSize={7} dominantBaseline="central" textAnchor="middle" className="floor-target-text">
            {selected}
          </text>
        </g>
      )}
    </svg>
  );
}
