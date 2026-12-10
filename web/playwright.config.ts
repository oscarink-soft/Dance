import { defineConfig, devices } from "@playwright/test";

/*
 * Pruebas de punta a punta del sitio. Usan el reproductor de prueba (YouTube no participa) y la
 * comunidad de prueba; las que hablan con Supabase llegan con el resto del sitio.
 */
export default defineConfig({
  testDir: "./e2e",
  fullyParallel: false,
  workers: 1,
  reporter: "list",
  timeout: 60_000,
  use: {
    baseURL: "http://localhost:3100",
    trace: "off",
    locale: "es-MX",
  },
  webServer: {
    command: "npm run build:e2e && npm run start:e2e",
    url: "http://localhost:3100",
    reuseExistingServer: !process.env.CI,
    timeout: 240_000,
    env: { NEXT_TELEMETRY_DISABLED: "1" },
  },
  projects: [
    { name: "escritorio", use: { ...devices["Desktop Chrome"], viewport: { width: 1440, height: 1000 } } },
  ],
});
