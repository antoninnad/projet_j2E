import { defineConfig } from "@playwright/test"

const port = process.env.E2E_PORT ?? "8687"

export default defineConfig({
  testDir: "./e2e",
  workers: 1,
  forbidOnly: !!process.env.CI,
  reporter: "list",
  use: {
    browserName: "chromium",
    baseURL: `http://127.0.0.1:${port}`,
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  webServer: {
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
