import { render, screen } from "@testing-library/react";
import { describe, expect, it } from "vitest";
import { SiteName, siteDisplayName } from "./SiteName";

// コンポーネントのテストのサンプル（docs/testing.md）
describe("SiteName（FR-SITE-03）", () => {
  it("日本語名があれば、日本語名を出す", () => {
    render(<SiteName site={{ id: 688, nameJa: "古都京都の文化財", nameEn: "Historic Monuments of Ancient Kyoto" }} />);
    expect(screen.getByText("古都京都の文化財")).toBeDefined();
  });

  it("日本語名がなければ、英語名を出し、言語を英語にする", () => {
    render(<SiteName site={{ id: 1, nameJa: null, nameEn: "Galápagos Islands" }} />);
    expect(screen.getByText("Galápagos Islands").getAttribute("lang")).toBe("en");
  });

  it("siteDisplayName は、表示に使う名前を返す", () => {
    expect(siteDisplayName({ id: 2, nameJa: null, nameEn: "City of Quito" })).toBe("City of Quito");
  });
});
