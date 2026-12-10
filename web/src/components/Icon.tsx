/*
 * Íconos de línea propios (sin librería). Se muestran sobre un cuadro de fondo (.icon-square).
 */
const PATHS = {
  play: "M8 5.5v13l10.5-6.5z",
  pause: "M8 5h3v14H8zM13 5h3v14h-3z",
  back: "M11 7 6 12l5 5M6 12h12",
  link: "M10 14a4 4 0 0 0 5.7 0l3-3a4 4 0 0 0-5.7-5.7l-1 1M14 10a4 4 0 0 0-5.7 0l-3 3a4 4 0 0 0 5.7 5.7l1-1",
  tap: "M9 11V5.5a1.5 1.5 0 0 1 3 0V11m0-1.5a1.5 1.5 0 0 1 3 0V12m0-1a1.5 1.5 0 0 1 3 0v4a5 5 0 0 1-5 5h-1.2a5 5 0 0 1-4-2l-2.6-3.6a1.5 1.5 0 0 1 2.3-1.9L9 14",
  metronome: "M9 3h6l3.5 18h-13zM12 17l4-9M7 16h10",
  check: "m5 12.5 4.5 4.5L19 7.5",
  plus: "M12 5v14M5 12h14",
  trash: "M5 7h14M10 7V5h4v2M7 7l1 12h8l1-12",
  sun: "M12 4v2M12 18v2M4 12h2M18 12h2M6.3 6.3l1.4 1.4M16.3 16.3l1.4 1.4M6.3 17.7l1.4-1.4M16.3 7.7l1.4-1.4M12 8.5a3.5 3.5 0 1 0 0 7 3.5 3.5 0 0 0 0-7z",
  moon: "M19 14.5A7.5 7.5 0 0 1 9.5 5a7.5 7.5 0 1 0 9.5 9.5z",
  music: "M9 18V6l10-2v12M9 18a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0zM19 16a2.5 2.5 0 1 1-5 0 2.5 2.5 0 0 1 5 0z",
  warning: "M12 4 3 20h18zM12 10v4.5M12 17.5v.5",
  info: "M12 11v6M12 7.5v.5M12 3a9 9 0 1 0 0 18 9 9 0 0 0 0-18z",
  foot: "M12 3c-2.5 0-4 2.5-4 6.5S9 16 9 18.5 10 21 12 21s3-1 3-2.5S16 13.5 16 9.5 14.5 3 12 3z",
  undo: "M9 8H15a4 4 0 0 1 0 8H8M9 8l3-3M9 8l3 3",
  speed: "M4 16a8 8 0 1 1 16 0M12 16l4-5",
} as const;

export type IconName = keyof typeof PATHS;

const FILLED: IconName[] = ["play", "pause"];

export function Icon({ name, label }: { name: IconName; label?: string }) {
  const filled = FILLED.includes(name);
  return (
    <svg
      viewBox="0 0 24 24"
      fill={filled ? "currentColor" : "none"}
      stroke={filled ? "none" : "currentColor"}
      strokeWidth={1.8}
      strokeLinecap="round"
      strokeLinejoin="round"
      aria-hidden={label ? undefined : true}
      role={label ? "img" : undefined}
      aria-label={label}
    >
      <path d={PATHS[name]} />
    </svg>
  );
}

export function IconSquare({ name }: { name: IconName }) {
  return (
    <span className="icon-square">
      <Icon name={name} />
    </span>
  );
}
