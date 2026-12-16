import { fireEvent, render, screen } from "@testing-library/react";
import { describe, expect, it, vi } from "vitest";
import type { Post } from "@/lib/posts";
import { PostCard } from "./PostCard";

const post = (over: Partial<Post> = {}): Post => ({
  id: "p1",
  brigadeId: "b1",
  site: { id: 1110, nameJa: "マカオ歴史地区", nameEn: "Historic Centre of Macao" },
  author: { id: "u2", displayName: "けんた", avatarUrl: null },
  dishName: "エッグタルト",
  memo: "サクサク",
  recipe: "1. 生地を焼く",
  referenceUrl: "https://example.com/recipe",
  photos: [
    { id: "f1", url: "https://s3.example/1.jpg" },
    { id: "f2", url: "https://s3.example/2.jpg" },
  ],
  createdAt: "2026-12-16T00:00:00Z",
  updatedAt: "2026-12-16T00:00:00Z",
  canEdit: false,
  canDelete: false,
  ...over,
});

// ごはん投稿の 1 件（ボタンの出し分けは、サーバーが返す canEdit・canDelete のとおり）
describe("PostCard", () => {
  it("料理名、遺産、写真を出し、写真を切り替えられる", () => {
    render(<PostCard post={post()} onDeleted={() => {}} />);
    expect(screen.getByRole("heading", { name: "エッグタルト" })).toBeDefined();
    expect(screen.getByRole("link", { name: /マカオ歴史地区/ }).getAttribute("href")).toBe("/brigades/b1/sites/1110");
    const img = screen.getByRole("img", { name: "エッグタルト（1 枚目）" });
    expect(img.getAttribute("src")).toBe("https://s3.example/1.jpg");
    fireEvent.click(screen.getByRole("button", { name: "2 枚目の写真" }));
    expect(screen.getByRole("img", { name: "エッグタルト（2 枚目）" }).getAttribute("src")).toBe("https://s3.example/2.jpg");
  });

  it("作り方と参考のリンクは、開くと出る", () => {
    render(<PostCard post={post()} onDeleted={() => {}} />);
    expect(screen.queryByText("1. 生地を焼く")).toBeNull();
    fireEvent.click(screen.getByRole("button", { name: "▼ 作り方を見る" }));
    expect(screen.getByText("1. 生地を焼く")).toBeDefined();
    expect(screen.getByRole("link", { name: "参考にしたレシピ ↗" }).getAttribute("rel")).toContain("noopener");
  });

  it("ほかの人の投稿には、編集も削除も出ない", () => {
    render(<PostCard post={post()} onDeleted={() => {}} />);
    expect(screen.queryByText("編集")).toBeNull();
    expect(screen.queryByText("削除")).toBeNull();
  });

  it("自分の投稿には編集と削除、団長には削除だけが出る", () => {
    const { unmount } = render(<PostCard post={post({ canEdit: true, canDelete: true })} onDeleted={() => {}} />);
    expect(screen.getByText("編集")).toBeDefined();
    expect(screen.getByText("削除")).toBeDefined();
    unmount();
    render(<PostCard post={post({ canDelete: true })} onDeleted={() => {}} />);
    expect(screen.queryByText("編集")).toBeNull();
    expect(screen.getByText("削除")).toBeDefined();
  });

  it("削除すると API を呼んで、一覧から消す", async () => {
    document.cookie = "XSRF-TOKEN=t; path=/";
    vi.stubGlobal("confirm", () => true);
    const fetchMock = vi.fn(async () => new Response(null, { status: 204 }));
    vi.stubGlobal("fetch", fetchMock);
    const onDeleted = vi.fn();
    render(<PostCard post={post({ canEdit: true, canDelete: true })} onDeleted={onDeleted} />);
    fireEvent.click(screen.getByText("削除"));
    await vi.waitFor(() => expect(onDeleted).toHaveBeenCalled());
    expect(fetchMock).toHaveBeenCalledWith("/api/posts/p1", expect.objectContaining({ method: "DELETE" }));
    vi.unstubAllGlobals();
  });
});
