import { expect, test } from "@playwright/test";
import { createBrigade, issueInvite, joinAsNewUser, newUserPage, openSite, postDish, signUp, uniqueLoginId, visible } from "./support";

// 2 人のシナリオ（FR-TEAM、FR-POST、FR-MAP、FR-TEAM-06、07）。Cookie を共有しない 2 つの画面で、本物のバックエンドと S3 を使う

test("招待リンクで仲間が参加し、お題の料理を投稿すると、団長の画面にスタンプとお題クリアが出る", async ({ page, browser }) => {
  const leader = page;
  const member = await newUserPage(browser);
  const brigadeName = `E2E ${uniqueLoginId("b")}`;

  // 団長：登録して旅団を作り、招待リンクを発行する
  await signUp(leader, uniqueLoginId("leader"), "だんちょう");
  const brigadeId = await createBrigade(leader, brigadeName);
  const invite = await issueInvite(leader, brigadeId);

  // 仲間：招待リンクを開き、登録してから参加する
  await joinAsNewUser(member, invite, uniqueLoginId("member"), "なかま");
  await expect(visible(member.getByRole("heading", { name: `🚩 ${brigadeName}` }))).toBeVisible();

  // 仲間：マカオをお題にする
  await openSite(member, brigadeId, "マカオ", "マカオ歴史地区");
  await visible(member.getByRole("button", { name: "お題にする" })).click();
  await expect(visible(member.getByText("いまのお題"))).toBeVisible();

  // 団長の画面：お題と、決めた人が出る
  await leader.goto(`/brigades/${brigadeId}`);
  await expect(visible(leader.getByText("なかまさんが決めました"))).toBeVisible();
  await expect(visible(leader.getByText("スタンプ", { exact: false })).first()).toContainText("0");

  // 仲間：お題の料理を写真つきで投稿する
  await openSite(member, brigadeId, "マカオ", "マカオ歴史地区");
  await postDish(member, "エッグタルト");
  await expect(visible(member.getByText("🎉 お題クリア！"))).toBeVisible();

  // 団長の画面：お題クリア、スタンプ 1・1 か国、地図のピン、タイムラインの写真
  await leader.reload();
  await expect(visible(leader.getByText("🎉 お題クリア！"))).toBeVisible();
  await expect(visible(leader.getByText("なかまさんが「エッグタルト」を作りました"))).toBeVisible();
  await expect(visible(leader.getByRole("region", { name: /スタンプ 1 個、1 か国/ }))).toBeVisible();
  await expect(visible(leader.getByRole("button", { name: "マカオ歴史地区" }))).toBeVisible(); // 地図のピン
  const img = visible(leader.getByRole("img", { name: "エッグタルト（1 枚目）" }));
  await expect(img).toBeVisible();
  // 写真は S3 から読めている（壊れた画像ではない）
  await expect.poll(() => img.evaluate((el: HTMLImageElement) => el.complete && el.naturalWidth)).toBeGreaterThan(0);

  // 団長は、仲間の投稿を削除できる（編集はできない）
  const card = visible(leader.getByRole("article").filter({ hasText: "エッグタルト" }));
  await expect(card.getByRole("link", { name: "編集" })).toHaveCount(0);
  leader.once("dialog", (d) => d.accept());
  await card.getByRole("button", { name: "削除" }).click();
  await expect(card).toHaveCount(0);
  await leader.reload();
  await expect(visible(leader.getByRole("region", { name: /スタンプ 0 個、0 か国/ }))).toBeVisible();
});
