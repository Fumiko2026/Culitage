import { render, screen } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { AuthProvider } from "@/lib/auth";
import { BrigadeContext } from "@/lib/brigade-context";
import type { Brigade } from "@/lib/brigades";
import BrigadeSettings from "./page";

vi.mock("next/navigation", () => ({ useRouter: () => ({ replace: vi.fn() }) }));

const json = (body: unknown) =>
  new Response(JSON.stringify(body), { status: 200, headers: { "Content-Type": "application/json" } });

const user = (id: string, displayName: string) => ({ id, displayName, avatarUrl: null });

// 旅団の設定：役割によって、出すボタンが変わる（要件定義書 3 章の権限表。守るのはサーバー）
function setup(myRole: "leader" | "member", meId: string) {
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string) => {
      if (url === "/api/me") return json({ ...user(meId, "わたし"), loginId: "me" });
      if (url.endsWith("/members"))
        return json([
          { user: user("u1", "デモ"), role: "leader", joinedAt: "2026-12-01T00:00:00Z" },
          { user: user("u2", "けんた"), role: "member", joinedAt: "2026-12-02T00:00:00Z" },
        ]);
      if (url.endsWith("/invites"))
        return json([
          {
            id: "i1",
            createdBy: user("u1", "デモ"),
            createdAt: "2026-12-16T00:00:00Z",
            expiresAt: "2026-12-23T00:00:00Z",
            canRevoke: myRole === "leader",
          },
        ]);
      throw new Error(`想定していない URL: ${url}`);
    }),
  );
  const brigade: Brigade = {
    id: "b1",
    name: "ごはん旅団",
    myRole,
    memberCount: 2,
    createdAt: "2026-12-01T00:00:00Z",
    topic: null,
  };
  render(
    <AuthProvider>
      <BrigadeContext.Provider value={{ brigade, reload: async () => {} }}>
        <BrigadeSettings />
      </BrigadeContext.Provider>
    </AuthProvider>,
  );
}

describe("旅団の設定", () => {
  beforeEach(() => vi.unstubAllGlobals());
  afterEach(() => vi.unstubAllGlobals());

  it("団長には、旅団名の変更、外す、無効にする、旅団の削除が出る", async () => {
    setup("leader", "u1");
    expect(await screen.findByText("外す")).toBeDefined();
    expect(screen.getByLabelText("旅団名")).toBeDefined();
    expect(screen.getByRole("button", { name: "無効にする" })).toBeDefined();
    expect(screen.getByRole("button", { name: "旅団を削除する" })).toBeDefined();
    expect(screen.queryByRole("button", { name: "旅団から抜ける" })).toBeNull();
  });

  it("団員には、外す、ほかの人のリンクの無効化、旅団の削除が出ず、抜けるが出る", async () => {
    setup("member", "u2");
    expect(await screen.findByText("けんた")).toBeDefined();
    expect(screen.queryByText("外す")).toBeNull();
    expect(screen.queryByLabelText("旅団名")).toBeNull();
    expect(screen.queryByRole("button", { name: "無効にする" })).toBeNull();
    expect(screen.queryByRole("button", { name: "旅団を削除する" })).toBeNull();
    expect(screen.getByRole("button", { name: "旅団から抜ける" })).toBeDefined();
    expect(screen.getByText("2026/12/23 まで", { exact: false })).toBeDefined();
  });
});
