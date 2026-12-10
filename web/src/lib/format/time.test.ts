import { describe, expect, it } from "vitest";
import { formatBpm, formatMs, parseTime } from "./time";

describe("tiempos", () => {
  it("escribe minutos, segundos y milisegundos", () => {
    expect(formatMs(12_340)).toBe("0:12.340");
    expect(formatMs(83_450)).toBe("1:23.450");
    expect(formatMs(83_450, false)).toBe("1:23");
    expect(formatMs(-500)).toBe("−0:00.500");
  });

  it("lee lo que escribe la persona", () => {
    expect(parseTime("1:23.450")).toBe(83_450);
    expect(parseTime("1:23.45")).toBe(83_450);
    expect(parseTime("1:23,4")).toBe(83_400);
    expect(parseTime("83")).toBe(83_000);
    expect(parseTime(" 0:12.340 ")).toBe(12_340);
    expect(parseTime("1:75")).toBeNull();
    expect(parseTime("abc")).toBeNull();
  });

  it("escribe el tempo sin ceros de más", () => {
    expect(formatBpm(180)).toBe("180");
    expect(formatBpm(180.4)).toBe("180.4");
    expect(formatBpm(96.125)).toBe("96.13");
  });
});
