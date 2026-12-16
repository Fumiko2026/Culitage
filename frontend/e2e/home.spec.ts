import { expect, test } from "@playwright/test";

// E2E のサンプル（土台の確認）。本物のバックエンドを使うシナリオは Phase 8 で足す。
// ここではバックエンドを動かさないので、ログインしていない扱いになる
test("ログインしていなければ、ログイン画面に移る", async ({ page }) => {
  await page.goto("/");
  await expect(page).toHaveURL(/\/login$/);
  await expect(page.getByRole("heading", { name: "世界遺産ごはん旅団" })).toBeVisible();
  await expect(page).toHaveTitle("世界遺産ごはん旅団");
});
