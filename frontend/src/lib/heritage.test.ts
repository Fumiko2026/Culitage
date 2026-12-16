import { describe, expect, it } from "vitest";
import { filterSites, type Heritage, type SiteSummary } from "./heritage";

const site = (id: number, nameJa: string | null, nameEn: string, countryCodes: string[], category: SiteSummary["category"]) =>
  ({ id, nameJa, nameEn, countryCodes, category, inscribedYear: null, latitude: null, longitude: null }) as SiteSummary;

const sites = [
  site(688, "古都京都の文化財", "Historic Monuments of Ancient Kyoto", ["JPN"], "cultural"),
  site(1110, "マカオ歴史地区", "Historic Centre of Macao", ["CHN"], "cultural"),
  site(1, null, "Galápagos Islands", ["ECU"], "natural"),
  site(155, "ニンバ山厳正自然保護区", "Mount Nimba Strict Nature Reserve", ["CIV", "GIN"], "natural"),
];
const h: Heritage = {
  sites,
  siteById: new Map(sites.map((s) => [s.id, s])),
  countryByCode: new Map(
    [
      { code: "JPN", nameJa: "日本", nameEn: "Japan", continent: "Asia" },
      { code: "CHN", nameJa: "中華人民共和国", nameEn: "China", continent: "Asia" },
      { code: "ECU", nameJa: "エクアドル", nameEn: "Ecuador", continent: "South America" },
      { code: "CIV", nameJa: "コートジボワール", nameEn: "Côte d'Ivoire", continent: "Africa" },
      { code: "GIN", nameJa: "ギニア", nameEn: "Guinea", continent: "Africa" },
    ].map((c) => [c.code, c]),
  ),
  attribution: "",
};
const ids = (f: Partial<Parameters<typeof filterSites>[1]>) =>
  filterSites(h, { query: "", region: "", category: "", ...f }).map((s) => s.id);

// 世界遺産の検索と絞り込み（FR-SITE-01）
describe("filterSites", () => {
  it("日本語名、英語名（大文字小文字を区別しない）、国の名前（日本語・英語）で探せる", () => {
    expect(ids({ query: "京都" })).toEqual([688]);
    expect(ids({ query: "galápagos" })).toEqual([1]);
    expect(ids({ query: "日本" })).toEqual([688]);
    expect(ids({ query: "guinea" })).toEqual([155]);
  });

  it("地域と区分で絞り込める。国境をまたぐ遺産は、どちらの国の地域でも出る", () => {
    expect(ids({ region: "Asia" })).toEqual([688, 1110]);
    expect(ids({ region: "Africa", category: "natural" })).toEqual([155]);
    expect(ids({ category: "natural", query: "ecuador" })).toEqual([1]);
  });

  it("スタンプの有無で絞り込める", () => {
    const stamped = new Set([688, 1]);
    expect(ids({ stamp: "yes", stamped })).toEqual([688, 1]);
    expect(ids({ stamp: "no", stamped })).toEqual([1110, 155]);
    expect(ids({ stamp: "yes", stamped, category: "natural" })).toEqual([1]);
  });

  it("何も指定しなければ全部", () => {
    expect(ids({})).toHaveLength(4);
  });
});
