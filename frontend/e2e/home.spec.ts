import { expect, test } from "@playwright/test";

// E2E のサンプル（土台の確認）。主要な流れのシナリオは Phase 8 で足す
test("トップページに、アプリの名前が出る", async ({ page }) => {
  await page.goto("/");
  await expect(page.getByRole("heading", { name: "世界遺産ごはん旅団" })).toBeVisible();
  await expect(page).toHaveTitle("世界遺産ごはん旅団");
});
