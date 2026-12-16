import { defineConfig, devices } from "@playwright/test";

// E2E テストの設定（docs/testing.md の「E2E」）。本物のバックエンド・DB・S3 を使う。
// - バックエンド：docker compose の e2e プロファイル（PostgreSQL、RustFS、本番と同じ backend のイメージ）。localhost:8080
// - フロント：ビルド済みの standalone（Docker イメージと同じ形）を、ポート 3100 で起動する。/api は rewrites で 8080 へ
// ローカル：`npx playwright install chromium`（初回のみ）、`npm run build`、`npm run e2e`
const port = 3100; // 開発サーバー（3000）と分ける
const repoRoot = "..";

export default defineConfig({
  testDir: "./e2e",
  forbidOnly: !!process.env.CI,
  retries: process.env.CI ? 1 : 0,
  // 起動直後は、バックエンド（JVM）もフロントも温まっていないので、最初のテストが遅くなる。CI では余裕を持たせる
  timeout: process.env.CI ? 60_000 : 30_000,
  // テストはそれぞれ新しいユーザーで動くので、並列にしても干渉しない
  fullyParallel: true,
  workers: process.env.CI ? 2 : undefined,
  reporter: process.env.CI ? [["github"], ["html", { open: "never" }]] : "list",
  use: {
    baseURL: `http://localhost:${port}`,
    // 失敗したテストの調査用に、操作の記録とスクリーンショットを残す（CI では成果物として保存する）
    trace: "retain-on-failure",
    screenshot: "only-on-failure",
  },
  // スマホの幅で使う前提（NFR-01）なので、スマホの画面で確かめる
  projects: [{ name: "mobile", use: { ...devices["Pixel 7"] } }],
  webServer: [
    {
      // E2E 用のバックエンド。前景で起動し、テストが終わると止める（ローカルで起動済みなら、それを使う）
      command: `docker compose --project-directory ${repoRoot} --profile e2e up --build postgres s3 s3-init backend`,
      url: "http://localhost:8080/actuator/health",
      reuseExistingServer: !process.env.CI,
      // 初回は backend のイメージのビルド（Gradle）があるので長めに待つ
      timeout: 600_000,
      stdout: "ignore",
      stderr: "pipe",
    },
    {
      // 本番（Docker イメージ）と同じ、standalone のビルドを起動する。`npm run build` を先に実行しておく
      command:
        "rm -rf .next/standalone/.next/static .next/standalone/public && " +
        "cp -r .next/static .next/standalone/.next/static && cp -r public .next/standalone/public && " +
        `PORT=${port} HOSTNAME=localhost node .next/standalone/server.js`,
      url: `http://localhost:${port}/login`,
      reuseExistingServer: !process.env.CI,
      timeout: 60_000,
    },
  ],
});
