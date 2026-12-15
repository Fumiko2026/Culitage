"use client";

import { use } from "react";
import type { Category, Country, Site } from "./types";

// 世界遺産（Wikidata）と国境（Natural Earth を mapshaper で簡単にしたもの）を public/data から読む。
// 一度読んだら、モジュールの中で使い回す。

type CountryFeature = GeoJSON.Feature<
  GeoJSON.Geometry,
  { ISO_A3_EH: string; ADM0_A3: string; NAME_JA: string; NAME_EN: string; CONTINENT: string }
>;
export type CountriesGeoJson = GeoJSON.FeatureCollection<GeoJSON.Geometry, CountryFeature["properties"]>;

let sitesPromise: Promise<Site[]> | null = null;
let bordersPromise: Promise<CountriesGeoJson> | null = null;

function loadSites(): Promise<Site[]> {
  sitesPromise ??= fetch("/data/sites.json")
    .then((r) => r.json())
    .then((d: { sites: Site[] }) => d.sites);
  return sitesPromise;
}

/** 国境：Natural Earth 50m を mapshaper で 5% に簡単にしたもの（約 140KB。2026-12-16 決定） */
function loadBorders(): Promise<CountriesGeoJson> {
  bordersPromise ??= fetch("/data/countries.geojson").then((r) => r.json());
  return bordersPromise;
}

/** Natural Earth の国コード。ISO_A3 は -99 の国（フランスなど）があるので ISO_A3_EH を使う */
export const countryCode = (f: CountryFeature) =>
  f.properties.ISO_A3_EH !== "-99" ? f.properties.ISO_A3_EH : f.properties.ADM0_A3;

const CONTINENT_JA: Record<string, string> = {
  Asia: "アジア",
  Europe: "ヨーロッパ",
  Africa: "アフリカ",
  "North America": "北アメリカ",
  "South America": "南アメリカ",
  Oceania: "オセアニア",
  Antarctica: "南極",
  "Seven seas (open ocean)": "その他",
};
export const CONTINENTS = ["アジア", "ヨーロッパ", "アフリカ", "北アメリカ", "南アメリカ", "オセアニア"];

export const CATEGORY_LABEL: Record<Category, string> = {
  cultural: "文化遺産",
  natural: "自然遺産",
  mixed: "複合遺産",
};

export type Heritage = {
  sites: Site[];
  siteById: Map<number, Site>;
  countryByIso: Map<string, Country>;
};

let heritagePromise: Promise<Heritage> | null = null;

function loadHeritage(): Promise<Heritage> {
  heritagePromise ??= Promise.all([loadSites(), loadBorders()]).then(([sites, borders]) => {
    const countryByIso = new Map<string, Country>();
    for (const f of borders.features) {
      const iso3 = countryCode(f as CountryFeature);
      countryByIso.set(iso3, {
        iso3,
        nameJa: f.properties.NAME_JA || f.properties.NAME_EN,
        continent: CONTINENT_JA[f.properties.CONTINENT] ?? "その他",
      });
    }
    return { sites, siteById: new Map(sites.map((s) => [s.id, s])), countryByIso };
  });
  return heritagePromise;
}

/** 世界遺産のデータ（Suspense の中で使う）。use() は毎回同じ Promise で呼ぶ（条件付きで呼ばない） */
export function useHeritage(): Heritage {
  return use(loadHeritage());
}

export function useBorders(): CountriesGeoJson {
  return use(loadBorders());
}

/** 表示名：日本語名がなければ Wikidata の英語名（FR-SITE-03） */
export const siteName = (s: Site) => s.name_ja || s.name_en || `世界遺産 ${s.id}`;

export const countryNames = (s: Site, h: Heritage) =>
  s.countries.map((c) => (c.iso3 && h.countryByIso.get(c.iso3)?.nameJa) || c.name_en || "?").join("・");

export const continentsOf = (s: Site, h: Heritage) =>
  new Set(s.countries.map((c) => (c.iso3 && h.countryByIso.get(c.iso3)?.continent) || "その他"));
