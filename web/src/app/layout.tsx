import type { Metadata, Viewport } from "next";
import localFont from "next/font/local";
import { SiteHeader } from "@/components/SiteHeader";
import { THEME_SCRIPT } from "@/components/ThemeToggle";
import "./globals.css";

const bricolage = localFont({
  src: [
    { path: "./fonts/bricolage_grotesque_semibold.ttf", weight: "600" },
    { path: "./fonts/bricolage_grotesque_extrabold.ttf", weight: "800" },
  ],
  variable: "--font-bricolage",
  display: "swap",
});

const instrument = localFont({
  src: [
    { path: "./fonts/instrument_sans_regular.ttf", weight: "400" },
    { path: "./fonts/instrument_sans_medium.ttf", weight: "500" },
    { path: "./fonts/instrument_sans_semibold.ttf", weight: "600" },
  ],
  variable: "--font-instrument",
  display: "swap",
});

export const metadata: Metadata = {
  title: { default: "Dance", template: "%s · Dance" },
  description: "Coreografías sobre canciones de YouTube para practicar con la app Dance.",
};

export const viewport: Viewport = {
  themeColor: "#fff8ef",
};

export default function RootLayout({ children }: Readonly<{ children: React.ReactNode }>) {
  return (
    <html lang="es" className={`${bricolage.variable} ${instrument.variable}`} suppressHydrationWarning>
      <head>
        <script dangerouslySetInnerHTML={{ __html: THEME_SCRIPT }} />
      </head>
      <body>
        <SiteHeader />
        <main className="site-main">{children}</main>
      </body>
    </html>
  );
}
