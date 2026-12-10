/*
 * Lo que el editor le pide a la comunidad. La versión con Supabase llega con el resto del sitio;
 * mientras tanto hay una de prueba (NEXT_PUBLIC_COMMUNITY=demo) y una vacía (sin proyecto).
 */
import type { SongTimingJson } from "../choreography/types";

/** Un tiempo que alguien ya marcó sobre la misma canción, para no marcarlo otra vez. */
export interface SongMarking {
  shortId: string;
  title: string;
  author: string;
  startMs: number;
  endMs: number;
  timing: SongTimingJson;
}

export interface CommunityApi {
  /** false: el sitio todavía no está conectado a Supabase (no se puede entrar ni publicar). */
  readonly connected: boolean;
  markingsFor(youtubeId: string): Promise<SongMarking[]>;
}

const DEMO_MARKINGS: Record<string, SongMarking[]> = {
  "Ab3_x-9KLm0": [
    {
      shortId: "k3v9q2m7xa",
      title: "Básico con vuelta para empezar",
      author: "ana_baila",
      startMs: 9_670,
      endMs: 95_000,
      timing: { bpm: 180.4, firstOneMs: 12_330, segments: [{ fromMs: 60_200, bpm: 182 }] },
    },
  ],
};

class DemoCommunity implements CommunityApi {
  readonly connected = false;
  async markingsFor(youtubeId: string): Promise<SongMarking[]> {
    return DEMO_MARKINGS[youtubeId] ?? [];
  }
}

class OfflineCommunity implements CommunityApi {
  readonly connected = false;
  async markingsFor(): Promise<SongMarking[]> {
    return [];
  }
}

export function communityApi(): CommunityApi {
  return process.env.NEXT_PUBLIC_COMMUNITY === "demo" ? new DemoCommunity() : new OfflineCommunity();
}
