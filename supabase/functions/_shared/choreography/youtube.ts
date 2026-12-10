// Generado por web/scripts/sync-shared.mjs desde web/src/lib/choreography: no lo edites aquí.
/*
 * Enlaces de YouTube: de lo que la persona pega (youtu.be, watch, shorts, embed, music…) al id de
 * 11 caracteres que guarda el formato.
 */
import { YOUTUBE_ID } from "./validate.ts";

const HOSTS = new Set([
  "youtube.com",
  "www.youtube.com",
  "m.youtube.com",
  "music.youtube.com",
  "youtu.be",
  "www.youtube-nocookie.com",
  "youtube-nocookie.com",
]);

/** Id del video en [input], o null si no es un enlace de video de YouTube. */
export function youtubeId(input: string): string | null {
  const text = input.trim();
  if (YOUTUBE_ID.test(text)) return text;
  let url: URL;
  try {
    url = new URL(/^[a-z]+:\/\//i.test(text) ? text : `https://${text}`);
  } catch {
    return null;
  }
  const host = url.hostname.toLowerCase();
  if (!HOSTS.has(host)) return null;
  const parts = url.pathname.split("/").filter(Boolean);
  let candidate: string | null | undefined;
  if (host === "youtu.be") candidate = parts[0];
  else if (parts[0] === "watch") candidate = url.searchParams.get("v");
  else if (["shorts", "embed", "live", "v"].includes(parts[0])) candidate = parts[1];
  return candidate && YOUTUBE_ID.test(candidate) ? candidate : null;
}

/** Enlace para abrir el video en YouTube, en el segundo [startMs]. */
export function youtubeWatchUrl(id: string, startMs = 0): string {
  const seconds = Math.floor(startMs / 1000);
  return `https://www.youtube.com/watch?v=${id}${seconds > 0 ? `&t=${seconds}s` : ""}`;
}

/** Miniatura pública del video (no necesita la API). */
export function youtubeThumbnail(id: string): string {
  return `https://i.ytimg.com/vi/${id}/hqdefault.jpg`;
}

/** Códigos de error del reproductor: 101 y 150 = el dueño no permite insertarlo. */
export function playerErrorText(code: number): string {
  switch (code) {
    case 2:
      return "El enlace no es un video válido.";
    case 5:
      return "El navegador no pudo reproducir este video.";
    case 100:
      return "El video no existe o es privado.";
    case 101:
    case 150:
      return "Quien subió el video no permite verlo fuera de YouTube. Busca otra versión de la canción.";
    default:
      return `El reproductor de YouTube falló (código ${code}).`;
  }
}
