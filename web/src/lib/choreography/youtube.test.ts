import { describe, expect, it } from "vitest";
import { playerErrorText, youtubeId, youtubeWatchUrl } from "./youtube";

describe("enlaces de YouTube", () => {
  it.each([
    ["https://www.youtube.com/watch?v=Ab3_x-9KLm0", "Ab3_x-9KLm0"],
    ["https://youtube.com/watch?v=Ab3_x-9KLm0&t=42s&list=PL123", "Ab3_x-9KLm0"],
    ["https://m.youtube.com/watch?feature=share&v=Ab3_x-9KLm0", "Ab3_x-9KLm0"],
    ["https://music.youtube.com/watch?v=Ab3_x-9KLm0", "Ab3_x-9KLm0"],
    ["https://youtu.be/Ab3_x-9KLm0?si=abc", "Ab3_x-9KLm0"],
    ["youtu.be/Ab3_x-9KLm0", "Ab3_x-9KLm0"],
    ["https://www.youtube.com/shorts/Ab3_x-9KLm0", "Ab3_x-9KLm0"],
    ["https://www.youtube.com/embed/Ab3_x-9KLm0?start=10", "Ab3_x-9KLm0"],
    ["https://www.youtube-nocookie.com/embed/Ab3_x-9KLm0", "Ab3_x-9KLm0"],
    ["https://www.youtube.com/live/Ab3_x-9KLm0", "Ab3_x-9KLm0"],
    ["  Ab3_x-9KLm0  ", "Ab3_x-9KLm0"],
  ])("%s", (input, id) => {
    expect(youtubeId(input)).toBe(id);
  });

  it.each([
    "",
    "hola",
    "https://www.youtube.com/watch?v=corto",
    "https://www.youtube.com/@canal",
    "https://www.youtube.com/playlist?list=PL123",
    "https://vimeo.com/123456",
    "https://youtube.com.ejemplo.com/watch?v=Ab3_x-9KLm0",
    "https://www.tiktok.com/@alguien/video/123",
  ])("no es un video: %s", (input) => {
    expect(youtubeId(input)).toBeNull();
  });

  it("arma el enlace para ver el video desde un segundo", () => {
    expect(youtubeWatchUrl("Ab3_x-9KLm0")).toBe("https://www.youtube.com/watch?v=Ab3_x-9KLm0");
    expect(youtubeWatchUrl("Ab3_x-9KLm0", 12_900)).toBe("https://www.youtube.com/watch?v=Ab3_x-9KLm0&t=12s");
  });

  it("explica que el video no se puede insertar", () => {
    expect(playerErrorText(150)).toContain("no permite verlo fuera de YouTube");
    expect(playerErrorText(101)).toBe(playerErrorText(150));
  });
});
