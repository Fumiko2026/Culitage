import { defineConfig, devices } from "@playwright/test";

// E2E テストの設定（docs/testing.md の「E2E」）。Phase 6 では土台だけ。本物のバックエンドを使うシナリオは Phase 8 で足す。
// ローカル：`npx playwright install chromium`（初回のみ）、`npm run build`、`npm run e2e`
// フロントは、本番（Docker イメージ）と同じ standalone のビルドを、ポート 3100 で起動する（開発サーバーの 3000 と分ける）
const port = 3100;

export default defineConfig({
  testDir: "./e2e",
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  reporter: process.env.CI ? [["github"], ["html", { open: "never" }]] : "list",
  use: {
    baseURL: `http://localhost:${port}`,
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  // スマホの幅で使う前提（NFR-01）なので、スマホの画面で確かめる
  projects: [{ name: "mobile", use: { ...devices["Pixel 7"] } }],
  webServer: {
    command:
      "rm -rf .next/standalone/.next/static .next/standalone/public && " +
      "cp -r .next/static .next/standalone/.next/static && cp -r public .next/standalone/public && " +
      `PORT=${port} HOSTNAME=localhost node .next/standalone/server.js`,
    url: `http://localhost:${port}/`,
    reuseExistingServer: !process.env.CI,
    timeout: 60_000,
  },
});
