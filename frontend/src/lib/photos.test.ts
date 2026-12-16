import { afterEach, describe, expect, it, vi } from "vitest";
import { checkPhoto, uploadPhoto } from "./photos";

describe("checkPhoto（FR-POST-06）", () => {
  it("JPEG・PNG・WebP の 10MB まで", () => {
    expect(checkPhoto(new File(["x"], "a.jpg", { type: "image/jpeg" }))).toBeNull();
    expect(checkPhoto(new File(["x"], "a.gif", { type: "image/gif" }))).toContain("JPEG、PNG、WebP");
    const big = new File([new Uint8Array(10 * 1024 * 1024 + 1)], "big.png", { type: "image/png" });
    expect(checkPhoto(big)).toContain("10MB");
  });
});

describe("uploadPhoto", () => {
  afterEach(() => vi.unstubAllGlobals());

  it("開始 → S3 へフォームで送る（ファイルは最後）→ 完了 の順に呼ぶ", async () => {
    document.cookie = "XSRF-TOKEN=t; path=/";
    const calls: { url: string; init?: RequestInit }[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (url: string, init?: RequestInit) => {
        calls.push({ url, init });
        if (url === "/api/uploads")
          return new Response(
            JSON.stringify({ photoId: "f1", url: "https://s3.example/bucket", fields: { key: "post/u/f1", policy: "p" }, expiresAt: "x" }),
            { status: 201, headers: { "Content-Type": "application/json" } },
          );
        if (url === "https://s3.example/bucket") return new Response(null, { status: 204 });
        return new Response(JSON.stringify({ id: "f1", url: "https://s3.example/f1" }), {
          status: 200,
          headers: { "Content-Type": "application/json" },
        });
      }),
    );
    const photo = await uploadPhoto(new Blob(["jpeg"], { type: "image/jpeg" }), "post");
    expect(photo).toEqual({ id: "f1", url: "https://s3.example/f1" });
    expect(calls.map((c) => c.url)).toEqual(["/api/uploads", "https://s3.example/bucket", "/api/uploads/f1/complete"]);
    expect(JSON.parse(calls[0].init!.body as string)).toEqual({ purpose: "post", contentType: "image/jpeg", sizeBytes: 4 });
    const form = calls[1].init!.body as FormData;
    expect([...form.keys()]).toEqual(["key", "policy", "file"]);
  });

  it("S3 が断ったら、エラーにする（完了は呼ばない）", async () => {
    document.cookie = "XSRF-TOKEN=t; path=/";
    const urls: string[] = [];
    vi.stubGlobal(
      "fetch",
      vi.fn(async (url: string) => {
        urls.push(url);
        if (url === "/api/uploads")
          return new Response(JSON.stringify({ photoId: "f1", url: "https://s3.example/b", fields: {}, expiresAt: "x" }), {
            status: 201,
            headers: { "Content-Type": "application/json" },
          });
        return new Response("denied", { status: 403 });
      }),
    );
    await expect(uploadPhoto(new Blob(["x"], { type: "image/jpeg" }), "post")).rejects.toThrow("写真を送れませんでした");
    expect(urls).not.toContain("/api/uploads/f1/complete");
  });
});
