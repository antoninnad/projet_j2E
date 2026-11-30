import { defineConfig } from "@playwright/test"

const port = process.env.E2E_PORT ?? "8687"
const demoUrl = process.env.T48_DEMO_URL ? new URL(process.env.T48_DEMO_URL) : undefined
const loopback = demoUrl && ["localhost", "127.0.0.1", "[::1]"].includes(demoUrl.hostname)

if (demoUrl && (
  (demoUrl.protocol !== "https:" && !(loopback && demoUrl.protocol === "http:")) ||
  demoUrl.pathname !== "/" || demoUrl.search || demoUrl.hash || demoUrl.username || demoUrl.password
)) {
  throw new Error("T48_DEMO_URL doit contenir l'origine HTTPS de l'instance de démonstration (HTTP accepté en local).")
}

export default defineConfig({
  testDir: "./e2e",
  testMatch: demoUrl ? ["**/demo.spec.ts", "**/documents.spec.ts", "**/chat.spec.ts", "**/mobile.spec.ts"] : undefined,
  outputDir: demoUrl ? "./test-results/deployed" : "./test-results/local",
  workers: 1,
  forbidOnly: !!process.env.CI,
  reporter: "list",
  use: {
    browserName: "chromium",
    baseURL: demoUrl?.origin ?? `http://127.0.0.1:${port}`,
    // Caddy uses its own CA on the local rehearsal stack.
    ignoreHTTPSErrors: !!loopback,
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  webServer: demoUrl ? undefined : {
    command: "bash frontend/scripts/start-e2e-server.sh",
    cwd: "..",
    env: { SERVER_PORT: port },
    wait: { stdout: /Données de démo :/ },
    stdout: "pipe",
    reuseExistingServer: false,
    gracefulShutdown: { signal: "SIGTERM", timeout: 5000 },
    timeout: 180_000,
  },
})
