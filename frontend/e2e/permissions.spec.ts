import { expect, test } from "@playwright/test";
import { createBrigade, issueInvite, joinAsNewUser, newUserPage, openSite, postDish, signUp, uniqueLoginId, visible } from "./support";

// 権限（要件定義書 3 章、FR-POST-05、NFR-03）。画面だけでなく、API を直接呼んでも断られることを確かめる

test("旅団の外の人は、旅団も投稿も写真も見られない", async ({ page, browser }) => {
  await signUp(page, uniqueLoginId("owner"), "だんちょう");
  const brigadeId = await createBrigade(page, `E2E ${uniqueLoginId("p")}`);
  await openSite(page, brigadeId, "京都", "古都京都の文化財");
  await postDish(page, "湯豆腐");
  const postId = await visible(page.getByRole("link", { name: "編集" })).first().getAttribute("href").then((h) => h!.split("/")[4]);
  const photoUrl = await visible(page.getByRole("img", { name: "湯豆腐（1 枚目）" })).getAttribute("src");

  const outsider = await newUserPage(browser);
  await signUp(outsider, uniqueLoginId("outsider"), "そと");
  // 画面：旅団の URL を開いても、見られない
  await outsider.goto(`/brigades/${brigadeId}`);
  await expect(outsider.getByText("この旅団は見つからないか、団員だけが見られます。")).toBeVisible();
  // API：旅団、投稿の一覧、投稿 1 件は 404（あることを教えない）
  for (const path of [`/api/brigades/${brigadeId}`, `/api/brigades/${brigadeId}/posts`, `/api/posts/${postId}`]) {
    expect((await outsider.request.get(path)).status(), path).toBe(404);
  }
  // 写真の URL は署名付きで、期限（15 分）がある。URL の署名を消すと、S3 は断る
  const unsigned = photoUrl!.split("?")[0];
  expect((await outsider.request.get(unsigned)).status()).toBe(403);
});

test("団員は、ほかの人をキックできず、旅団名も変えられない", async ({ page, browser }) => {
  await signUp(page, uniqueLoginId("leader"), "だんちょう");
  const brigadeId = await createBrigade(page, `E2E ${uniqueLoginId("k")}`);
  const invite = await issueInvite(page, brigadeId);
  const member = await newUserPage(browser);
  await joinAsNewUser(member, invite, uniqueLoginId("member"), "なかま");

  // 画面：団員の設定画面には、外す・旅団名の変更・削除が出ない
  await member.goto(`/brigades/${brigadeId}/settings`);
  await expect(visible(member.getByRole("button", { name: "旅団から抜ける" }))).toBeVisible();
  await expect(visible(member.getByText("外す"))).toHaveCount(0);
  await expect(visible(member.getByRole("button", { name: "旅団を削除する" }))).toHaveCount(0);

  // API：直接呼んでも 403（CSRF トークンは、画面と同じく Cookie から取る）
  await member.request.get("/api/csrf");
  const token = (await member.context().cookies()).find((c) => c.name === "XSRF-TOKEN")!.value;
  const members = await (await member.request.get(`/api/brigades/${brigadeId}/members`)).json();
  const leaderId = members.find((m: { role: string }) => m.role === "leader").user.id;
  const headers = { "X-XSRF-TOKEN": token };
  expect((await member.request.delete(`/api/brigades/${brigadeId}/members/${leaderId}`, { headers })).status()).toBe(403);
  expect((await member.request.patch(`/api/brigades/${brigadeId}`, { headers, data: { name: "のっとり" } })).status()).toBe(403);
  expect((await member.request.delete(`/api/brigades/${brigadeId}`, { headers })).status()).toBe(403);
});
