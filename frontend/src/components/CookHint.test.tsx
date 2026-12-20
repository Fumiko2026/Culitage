import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { CookHint, recipeSearchUrl, wikipediaSearchUrl } from "./CookHint";

// 何を作ればよいかのヒント（FR-SITE-05）
describe("CookHint", () => {
  it("国の料理を作ろうと出し、国ごとに Wikipedia とレシピの検索リンクを出す", () => {
    render(<CookHint countries={[{ code: "KHM", nameJa: "カンボジア" }]} />);
    expect(screen.getByText("🍳 カンボジアの料理を作ろう")).toBeDefined();
    const wiki = screen.getByRole("link", { name: /カンボジアの料理を調べる/ });
    expect(wiki.getAttribute("href")).toBe(wikipediaSearchUrl("カンボジア"));
    expect(wiki.getAttribute("rel")).toContain("noopener");
    expect(screen.getByRole("link", { name: /レシピを探す/ }).getAttribute("href")).toBe(recipeSearchUrl("カンボジア"));
  });

  it("国境をまたぐ遺産は、国をすべて出す", () => {
    render(<CookHint countries={[{ code: "CIV", nameJa: "コートジボワール" }, { code: "GIN", nameJa: "ギニア" }]} />);
    expect(screen.getByText("🍳 コートジボワール・ギニアの料理を作ろう")).toBeDefined();
    expect(screen.getAllByRole("link", { name: /レシピを探す/ })).toHaveLength(2);
  });

  it("小さく出すときは、リンクを出さない", () => {
    render(<CookHint countries={[{ code: "JPN", nameJa: "日本" }]} compact />);
    expect(screen.queryByRole("link")).toBeNull();
  });

  it("検索の言葉は「国名 料理」をエンコードする", () => {
    expect(wikipediaSearchUrl("日本")).toBe("https://ja.wikipedia.org/w/index.php?search=%E6%97%A5%E6%9C%AC%20%E6%96%99%E7%90%86");
  });
});
