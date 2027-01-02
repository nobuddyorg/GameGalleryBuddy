import { defineConfig, devices } from "@playwright/test";

const APP = "http://127.0.0.1:8090/";

export default defineConfig({
  testDir: "./tests",
  forbidOnly: !!process.env.CI,
  reporter: [["list"], ["html", { open: "never" }]],
  use: {
    baseURL: APP,
    trace: "retain-on-failure",
    launchOptions: { executablePath: process.env.CHROME_PATH },
  },
  webServer: {
    command: "node serve.mjs",
    url: APP,
    timeout: 60_000,
    gracefulShutdown: { signal: "SIGTERM", timeout: 5_000 },
  },
  projects: [
    { name: "desktop", use: { ...devices["Desktop Chrome"] } },
    { name: "phone", use: { ...devices["Pixel 7"] } },
  ],
});
