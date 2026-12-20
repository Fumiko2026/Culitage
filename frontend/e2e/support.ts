import { deflateSync } from "node:zlib";
import { devices, expect, type Browser, type Locator, type Page } from "@playwright/test";

// E2E の共通の操作。テストはそれぞれ新しいユーザー（と旅団）で動く。

export const PASSWORD = "e2e-password-1";

/** テストごとに重ならないユーザー ID（英数字と _、3〜20 文字） */
export function uniqueLoginId(prefix: string): string {
  const suffix = `${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`;
  return `${prefix}_${suffix}`.slice(0, 20);
}

/** 見えている要素だけに絞る（Next.js は、前に開いた画面を、状態を保ったまま隠して残すため） */
export function visible(locator: Locator): Locator {
  return locator.filter({ visible: true });
}

/** 別のユーザー用に、Cookie を共有しないブラウザの画面を開く（2 人のやり取りを確かめるため） */
export async function newUserPage(browser: Browser): Promise<Page> {
  // playwright.config.ts の mobile と同じ、スマホの画面にする
  const context = await browser.newContext({ ...devices["Pixel 7"] });
  return context.newPage();
}

/** 画面から新規登録する（ログイン画面が開いている、または開いてから）。登録できたら、旅団一覧か、戻る先の画面へ移る */
export async function signUp(page: Page, loginId: string, displayName: string, open = true): Promise<void> {
  if (open) await page.goto("/login");
  await page.getByRole("tab", { name: "新規登録" }).click();
  await page.getByLabel(/ユーザー ID/).fill(loginId);
  await page.getByLabel(/表示名/).fill(displayName);
  await page.getByLabel(/パスワード/).fill(PASSWORD);
  await page.getByRole("button", { name: "登録して始める" }).click();
  await expect(page).not.toHaveURL(/\/login$/);
}

export async function logIn(page: Page, loginId: string, password = PASSWORD): Promise<void> {
  await page.goto("/login");
  await page.getByLabel(/ユーザー ID/).fill(loginId);
  await page.getByLabel(/パスワード/).fill(password);
  await page.getByRole("button", { name: "ログイン" }).click();
}

/** 旅団を作って、旅団ホームを開く。旅団の ID を返す */
export async function createBrigade(page: Page, name: string): Promise<string> {
  await page.goto("/brigades");
  await page.getByRole("button", { name: "＋ 旅団を作る" }).click();
  await page.getByLabel("新しい旅団の名前").fill(name);
  await page.getByRole("button", { name: "旅団を作る" }).click();
  await expect(page).toHaveURL(/\/brigades\/[0-9a-f-]{36}$/);
  await expect(visible(page.getByRole("heading", { name: `🚩 ${name}` }))).toBeVisible();
  return page.url().split("/").pop()!;
}

/** 旅団の設定で招待リンクを発行し、そのパス（/join/...）を返す */
export async function issueInvite(page: Page, brigadeId: string): Promise<string> {
  await page.goto(`/brigades/${brigadeId}/settings`);
  await page.getByRole("button", { name: "＋ 招待リンクを発行" }).click();
  const link = visible(page.getByText(/\/join\/[0-9a-f-]{36}/)).first();
  await expect(link).toBeVisible();
  return new URL((await link.textContent())!.trim()).pathname;
}

/** 招待リンクを開き、ログインしていなければ新規登録してから、旅団に参加する */
export async function joinAsNewUser(page: Page, invitePath: string, loginId: string, displayName: string): Promise<void> {
  await page.goto(invitePath);
  await expect(page).toHaveURL(/\/login$/); // ログインしていないので、ログイン画面へ
  await signUp(page, loginId, displayName, false);
  await expect(page).toHaveURL(new RegExp(`${invitePath}$`)); // 登録のあとに招待の画面へ戻る
  await page.getByRole("button", { name: "旅団に参加する" }).click();
  await expect(page).toHaveURL(/\/brigades\/[0-9a-f-]{36}$/);
}

/** テスト用の写真（PNG）。ブラウザで読める本物の画像（単色）を作る */
export function photo(name: string, rgb: [number, number, number] = [240, 160, 40]) {
  const width = 64;
  const height = 48;
  const row = Buffer.concat([Buffer.from([0]), Buffer.from(Array.from({ length: width }, () => rgb).flat())]);
  const raw = Buffer.concat(Array.from({ length: height }, () => row));
  const chunk = (type: string, data: Buffer) => {
    const t = Buffer.from(type);
    const len = Buffer.alloc(4);
    len.writeUInt32BE(data.length);
    const crc = Buffer.alloc(4);
    crc.writeUInt32BE(crc32(Buffer.concat([t, data])));
    return Buffer.concat([len, t, data, crc]);
  };
  const header = Buffer.alloc(13);
  header.writeUInt32BE(width, 0);
  header.writeUInt32BE(height, 4);
  header.set([8, 2, 0, 0, 0], 8); // 8 ビット、RGB
  const buffer = Buffer.concat([
    Buffer.from([0x89, 0x50, 0x4e, 0x47, 0x0d, 0x0a, 0x1a, 0x0a]),
    chunk("IHDR", header),
    chunk("IDAT", deflateSync(raw)),
    chunk("IEND", Buffer.alloc(0)),
  ]);
  return { name, mimeType: "image/png", buffer };
}

function crc32(buf: Buffer): number {
  let c = ~0;
  for (const b of buf) {
    c ^= b;
    for (let k = 0; k < 8; k++) c = c & 1 ? (c >>> 1) ^ 0xedb88320 : c >>> 1;
  }
  return ~c >>> 0;
}

/** 世界遺産を探して、詳細を開く */
export async function openSite(page: Page, brigadeId: string, query: string, name: string): Promise<void> {
  await page.goto(`/brigades/${brigadeId}/sites`);
  await page.getByLabel("名前や国で探す").fill(query);
  await visible(page.getByRole("link", { name: new RegExp(name) })).first().click();
  await expect(visible(page.getByRole("heading", { name, level: 2 }))).toBeVisible();
}

/** 開いている遺産の詳細から、写真つきで料理を投稿する。投稿のあとは旅団ホームが開く */
export async function postDish(page: Page, dishName: string, photos = [photo("dish.png")]): Promise<void> {
  await visible(page.getByRole("link", { name: "📷 この遺産の料理を投稿" })).click();
  await page.getByLabel("写真を追加").setInputFiles(photos);
  // 写真は選んだらすぐ送る。送り終わると、ボタンが「投稿する」に戻る
  await expect(page.getByRole("button", { name: "投稿する" })).toBeEnabled({ timeout: 20_000 });
  await page.getByLabel(/料理名/).fill(dishName);
  await page.getByRole("button", { name: "投稿する" }).click();
  await expect(page).toHaveURL(/\/brigades\/[0-9a-f-]{36}$/);
}
