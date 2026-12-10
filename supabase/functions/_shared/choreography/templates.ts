// Generado por web/scripts/sync-shared.mjs desde web/src/lib/choreography: no lo edites aquí.
/*
 * Puntos de partida para dibujar los pasos. Las medidas son las de las lecciones de la app: pies a
 * 16 cm, un paso adelante o atrás de 16 cm y uno al lado de 13 cm.
 */
import type { FloorJson } from "./types.ts";

export interface FloorTemplate {
  id: string;
  name: string;
  description: string;
  floor: FloorJson;
}

const START: FloorJson["start"] = { left: [-8, 0], right: [8, 0] };

export const TEMPLATES: FloorTemplate[] = [
  {
    id: "basico",
    name: "Básico adelante y atrás",
    description: "Izquierdo adelante en el 1, derecho atrás en el 5.",
    floor: {
      start: START,
      steps: [
        { count: 1, foot: "left", to: [-8, 16] },
        { count: 2, foot: "right" },
        { count: 3, foot: "left", to: [-8, 0] },
        { count: 5, foot: "right", to: [8, -16] },
        { count: 6, foot: "left" },
        { count: 7, foot: "right", to: [8, 0] },
      ],
    },
  },
  {
    id: "lateral",
    name: "Básico lateral",
    description: "Izquierdo a la izquierda en el 1, derecho a la derecha en el 5.",
    floor: {
      start: START,
      steps: [
        { count: 1, foot: "left", to: [-21, 0] },
        { count: 2, foot: "right" },
        { count: 3, foot: "left", to: [-8, 0] },
        { count: 5, foot: "right", to: [21, 0] },
        { count: 6, foot: "left" },
        { count: 7, foot: "right", to: [8, 0] },
      ],
    },
  },
  {
    id: "cumbia",
    name: "Cumbia atrás y al centro",
    description: "Izquierdo atrás en el 1, derecho atrás en el 5; cada uno vuelve al centro.",
    floor: {
      start: START,
      steps: [
        { count: 1, foot: "left", to: [-8, -16] },
        { count: 2, foot: "right" },
        { count: 3, foot: "left", to: [-8, 0] },
        { count: 5, foot: "right", to: [8, -16] },
        { count: 6, foot: "left" },
        { count: 7, foot: "right", to: [8, 0] },
      ],
    },
  },
  {
    id: "lugar",
    name: "Marcar en su lugar",
    description: "Cambio de peso en cada tiempo, sin moverse.",
    floor: {
      start: START,
      steps: [
        { count: 1, foot: "left" },
        { count: 2, foot: "right" },
        { count: 3, foot: "left" },
        { count: 5, foot: "right" },
        { count: 6, foot: "left" },
        { count: 7, foot: "right" },
      ],
    },
  },
];

export function template(id: string): FloorTemplate {
  return TEMPLATES.find((t) => t.id === id) ?? TEMPLATES[0];
}

/** Copia profunda para que editar no cambie la plantilla. */
export function cloneFloor(floor: FloorJson): FloorJson {
  return {
    start: { left: [...floor.start.left], right: [...floor.start.right] },
    steps: floor.steps.map((s) => (s.to ? { count: s.count, foot: s.foot, to: [s.to[0], s.to[1]] } : { count: s.count, foot: s.foot })),
  };
}
