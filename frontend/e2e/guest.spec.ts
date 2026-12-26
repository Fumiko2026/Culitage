import { expect, test } from "@playwright/test";
import { visible } from "./support";

// ゲスト（FR-AUTH-04、05）。みんなで使うアカウントなので、ほかのテストに響く操作（投稿など）はしない

test("ゲストは、ボタン 1 つで見本の旅団を見られる", async ({ page }) => {
  await page.goto("/login");
  await expect(page.getByText("culitage_guest")).toBeVisible();
  await page.getByRole("button", { name: "ゲストで試す" }).click();
  await expect(page).toHaveURL(/\/brigades$/);
  await visible(page.getByRole("link", { name: /見本のごはん旅団/ })).click();
  await expect(visible(page.getByText("だし巻き卵"))).toBeVisible();

  // プロフィールは変えられない
  await page.goto("/profile");
  await page.getByLabel("表示名").fill("いたずら");
  await page.getByRole("button", { name: "保存する" }).click();
  await expect(page.getByText("ゲストではできません。新規登録すると使えます")).toBeVisible();
});
