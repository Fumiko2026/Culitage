import { expect, test } from "@playwright/test";
import { logIn, signUp, uniqueLoginId, visible } from "./support";

// 認証（FR-AUTH-01〜03）。本物のバックエンドを使う

test("登録・ログアウト・ログインと、表示名の変更", async ({ page }) => {
  const id = uniqueLoginId("auth");
  await signUp(page, id, "たびびと");
  await expect(page).toHaveURL(/\/brigades$/);
  await expect(page.getByText("まだ旅団に入っていません", { exact: false })).toBeVisible();

  // 表示名を変える
  await page.getByRole("link", { name: "プロフィール" }).click();
  await page.getByLabel("表示名").fill("たびびと隊長");
  await page.getByRole("button", { name: "保存する" }).click();
  await expect(page.getByRole("button", { name: "保存しました ✓" })).toBeVisible();

  // ログアウトすると、ログインが必要な画面はログイン画面へ移る
  await page.getByRole("button", { name: "ログアウト" }).click();
  await expect(page).toHaveURL(/\/login$/);
  await page.goto("/profile");
  await expect(page).toHaveURL(/\/login$/);

  // 間違ったパスワードは断られ、正しいパスワード（ID は大文字でもよい）で入れる
  await logIn(page, id, "wrong-password");
  await expect(page.getByText("ユーザー ID またはパスワードが違います")).toBeVisible();
  await logIn(page, id.toUpperCase());
  await expect(page).toHaveURL(/\/brigades$/);
  await page.goto("/profile");
  await expect(visible(page.getByLabel("表示名"))).toHaveValue("たびびと隊長");
});

test("ログインしていなければ、ログイン画面に移る", async ({ page }) => {
  await page.goto("/");
  await expect(page).toHaveURL(/\/login$/);
  await expect(page.getByRole("heading", { name: "世界遺産ごはん旅団" })).toBeVisible();
  await expect(page).toHaveTitle("世界遺産ごはん旅団");
});
