"use client";

import { useEffect, useRef, useState, useSyncExternalStore } from "react";
import { DemoPlayer } from "./demo";
import type { Player, PlayerSnapshot } from "./types";
import { YouTubePlayer } from "./youtube";

export function createPlayer(): Player {
  return process.env.NEXT_PUBLIC_PLAYER === "demo" ? new DemoPlayer() : new YouTubePlayer();
}

/** Un reproductor para toda la página (se crea una sola vez). */
export function usePlayer(): Player {
  const [player] = useState(createPlayer);
  useEffect(() => () => player.destroy(), [player]);
  return player;
}

export function usePlayerState(player: Player): PlayerSnapshot {
  return useSyncExternalStore(
    (listener) => player.subscribe(listener),
    () => player.snapshot(),
    () => player.snapshot(),
  );
}

/**
 * Tiempo de la canción en cada cuadro de animación. Solo lo usan los componentes que se mueven
 * (la cuenta, la vista previa), para no redibujar todo el editor 60 veces por segundo.
 */
export function useSongTime(player: Player): number {
  const [ms, setMs] = useState(() => player.currentMs());
  const frame = useRef(0);
  useEffect(() => {
    const tick = () => {
      setMs(player.currentMs());
      frame.current = requestAnimationFrame(tick);
    };
    frame.current = requestAnimationFrame(tick);
    return () => cancelAnimationFrame(frame.current);
  }, [player]);
  return ms;
}
