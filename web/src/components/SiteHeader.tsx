"use client";

import Link from "next/link";
import { usePathname } from "next/navigation";
import { ThemeToggle } from "./ThemeToggle";

const NAV = [
  { href: "/", label: "Explorar" },
  { href: "/crear", label: "Crear coreografía" },
];

export function SiteHeader() {
  const pathname = usePathname();
  return (
    <header className="site-header">
      <div className="site-header-inner">
        <Link href="/" className="wordmark">
          <span className="wordmark-mark" aria-hidden>
            <svg width="18" height="18" viewBox="0 0 24 24" fill="none">
              <path d="M8 4c-2 0-3 2-3 5s1 5 1 7 1 3 2.5 3S11 18 11 16.5 12 11 12 8.5 10 4 8 4z" fill="#1f1a16" />
              <path d="M16 8c-1.6 0-2.4 1.6-2.4 4s.8 4 .8 5.6.8 2.4 2 2.4 2-.8 2-2 .8-4.4.8-6.4S17.6 8 16 8z" fill="#1f1a16" opacity=".55" />
            </svg>
          </span>
          Dance
        </Link>
        <nav className="site-nav" aria-label="Principal">
          {NAV.map((item) => (
            <Link key={item.href} href={item.href} aria-current={pathname === item.href ? "page" : undefined}>
              {item.label}
            </Link>
          ))}
        </nav>
        <ThemeToggle />
      </div>
    </header>
  );
}
