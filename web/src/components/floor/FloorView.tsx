"use client";

/*
 * Vista superior animada de los pasos (solo lectura): cuadrícula, huellas numeradas y los pies en
 * el tiempo [beat]. Misma lectura que en la app: arriba está la pantalla, naranja es el pie
 * izquierdo y el pie relleno es el que lleva el peso.
 */
import { useMemo } from "react";
import { FOOT_HALF_LENGTH_CM, FOOT_HALF_WIDTH_CM, floorGrid, type Footwork, type FootworkState } from "@/lib/choreography/floor";
import type { FootName } from "@/lib/choreography/types";
import { countsLabel, placeLabels, solePath } from "./geometry";

interface Props {
  footwork: Footwork;
  /** Tiempos (con decimales) desde el primer 1. */
  beat: number;
  className?: string;
  /** Texto para lectores de pantalla. */
  label?: string;
}

export function FloorView({ footwork, beat, className, label }: Props) {
  const layout = useMemo(() => {
    const grid = floorGrid(footwork);
    const b = footwork.bounds;
    const minX = Math.min(b.minX - FOOT_HALF_WIDTH_CM, grid.xLines[0]);
    const maxX = Math.max(b.maxX + FOOT_HALF_WIDTH_CM, grid.xLines.at(-1)!);
    const minY = Math.min(b.minY - FOOT_HALF_LENGTH_CM, grid.yLines[0]);
    const maxY = Math.max(b.maxY + FOOT_HALF_LENGTH_CM, grid.yLines.at(-1)!);
    const span = Math.max(maxX - minX, maxY - minY);
    const font = Math.min(Math.max(span * 0.08, 5), 16);
    const gap = font * 0.35;
    const labels = placeLabels(footwork.marks, font, gap);
    const labelRoom = Math.max(...footwork.marks.map((m) => countsLabel(m.counts).length)) * font * 0.62 + gap;
    const guide = font * 2.2;
    const view = {
      x: minX - labelRoom - gap,
      y: -maxY - guide - font * 0.6,
      w: maxX - minX + 2 * (labelRoom + gap),
      h: maxY - minY + guide + font * 1.6,
    };
    return { grid, font, labels, view, minX, maxX, minY, maxY, guide };
  }, [footwork]);

  const state = footwork.stateAt(beat);
  const { grid, font, labels, view } = layout;
  const upcomingMark = footwork.marks.find((m) => m.foot === state.upcoming.foot && m.counts.includes(state.upcoming.count));
  const guideY = view.y + font * 0.9;
  const centerX = (layout.minX + layout.maxX) / 2;

  return (
    <svg
      className={`floor ${className ?? ""}`}
      viewBox={`${view.x} ${view.y} ${view.w} ${view.h}`}
      role="img"
      aria-label={label ?? "Vista de los pasos desde arriba"}
    >
      <line className="floor-guide" x1={centerX - view.w * 0.2} x2={centerX + view.w * 0.2} y1={guideY} y2={guideY} strokeWidth={font * 0.22} />
      <text className="floor-guide-text" x={centerX} y={guideY + font * 1.25} fontSize={font * 0.8} textAnchor="middle">
        Pantalla
      </text>
      <GridLines grid={grid} strokeWidth={font * 0.07} />
      {footwork.marks.map((mark) => {
        const highlighted = mark === upcomingMark;
        const at = labels.get(mark)!;
        return (
          <g key={`${mark.foot}${mark.counts.join()}`} className={`floor-mark floor-${mark.foot}`}>
            <path d={solePath(mark.foot, mark.at)} className={highlighted ? "floor-mark-sole is-next" : "floor-mark-sole"} strokeWidth={font * (highlighted ? 0.16 : 0.12)} strokeDasharray={`${font * 0.3} ${font * 0.22}`} />
            <text x={at[0]} y={at[1]} fontSize={font} dominantBaseline="central" textAnchor="middle" className="floor-mark-text">
              {mark.counts.map((count, i) => (
                <tspan key={count} className={highlighted && count === state.upcoming.count ? "is-strong" : "is-dim"}>
                  {i > 0 ? "·" : ""}
                  {count}
                </tspan>
              ))}
            </text>
          </g>
        );
      })}
      <Feet state={state} font={font} />
    </svg>
  );
}

export function GridLines({ grid, strokeWidth }: { grid: { xLines: number[]; yLines: number[] }; strokeWidth: number }) {
  const top = -grid.yLines.at(-1)!;
  const bottom = -grid.yLines[0];
  return (
    <g className="floor-grid" strokeWidth={strokeWidth}>
      {grid.xLines.map((x) => (
        <line key={`x${x}`} x1={x} x2={x} y1={top} y2={bottom} />
      ))}
      {grid.yLines.map((y) => (
        <line key={`y${y}`} x1={grid.xLines[0]} x2={grid.xLines.at(-1)} y1={-y} y2={-y} />
      ))}
    </g>
  );
}

/** Los dos pies; el libre primero para que, si se cruzan, el del peso quede encima. */
export function Feet({ state, font }: { state: Pick<FootworkState, "feet" | "weight">; font: number }) {
  const order: FootName[] = state.weight === "left" ? ["right", "left"] : ["left", "right"];
  return (
    <g>
      {order.map((foot) => {
        const at = state.feet[foot];
        const loaded = foot === state.weight;
        return (
          <g key={foot} className={`floor-foot floor-${foot} ${loaded ? "is-loaded" : "is-free"}`}>
            <path d={solePath(foot, at)} strokeWidth={font * 0.16} />
            <text x={at[0]} y={-at[1]} fontSize={7} dominantBaseline="central" textAnchor="middle">
              {foot === "left" ? "I" : "D"}
            </text>
          </g>
        );
      })}
    </g>
  );
}
