/** "1:23.450" (minutos:segundos.milisegundos). */
export function formatMs(ms: number, withMillis = true): string {
  const sign = ms < 0 ? "−" : "";
  const total = Math.abs(Math.round(ms));
  const minutes = Math.floor(total / 60_000);
  const seconds = Math.floor((total % 60_000) / 1000);
  const millis = total % 1000;
  const base = `${sign}${minutes}:${String(seconds).padStart(2, "0")}`;
  return withMillis ? `${base}.${String(millis).padStart(3, "0")}` : base;
}

/** Lee "1:23.450", "1:23", "83.45" o "83"; null si no se entiende. */
export function parseTime(text: string): number | null {
  const match = text.trim().match(/^(?:(\d+):)?(\d+)(?:[.,](\d{1,3}))?$/);
  if (!match) return null;
  const minutes = Number(match[1] ?? 0);
  const seconds = Number(match[2]);
  if (match[1] !== undefined && seconds >= 60) return null;
  const millis = match[3] ? Number(match[3].padEnd(3, "0")) : 0;
  return minutes * 60_000 + seconds * 1000 + millis;
}

/** "180.4" sin ceros de más. */
export function formatBpm(bpm: number): string {
  return String(Math.round(bpm * 100) / 100);
}
