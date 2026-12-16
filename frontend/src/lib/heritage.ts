"use client";

import { useEffect, useState } from "react";
import type { components } from "@/api/schema";
import { api } from "@/lib/api";

// 世界遺産と国（GET /api/sites）。全 1,273 件を 1 回読んで、検索と絞り込みは画面で行う（docs/api-design.md の 2.3 節）。
// 一度読んだら、画面を移っても使い回す（ブラウザも 1 日覚えている）

type S = components["schemas"];
export type SiteSummary = S["SiteSummary"];
export type SiteDetail = S["SiteDetail"];
export type Country = S["Country"];
export type Category = S["Category"];

export type Heritage = {
  sites: SiteSummary[];
  siteById: Map<number, SiteSummary>;
  countryByCode: Map<string, Country>;
  attribution: string;
};

let heritagePromise: Promise<Heritage> | null = null;

export function loadHeritage(): Promise<Heritage> {
  heritagePromise ??= api.get<S["SiteCatalog"]>("/sites").then(
    (c) => ({
      sites: c.sites,
      siteById: new Map(c.sites.map((s) => [s.id, s])),
      countryByCode: new Map(c.countries.map((x) => [x.code, x])),
      attribution: c.attribution,
    }),
    (e) => {
      heritagePromise = null; // 失敗したら、次に読み直せるようにする
      throw e;
    },
  );
  return heritagePromise;
}

/** 世界遺産のデータ。読み込み中は null */
export function useHeritage(): { heritage: Heritage | null; error: unknown } {
  const [heritage, setHeritage] = useState<Heritage | null>(null);
  const [error, setError] = useState<unknown>(null);
  useEffect(() => {
    let cancelled = false;
    loadHeritage().then(
      (h) => !cancelled && setHeritage(h),
      (e) => !cancelled && setError(e),
    );
    return () => {
      cancelled = true;
    };
  }, []);
  return { heritage, error };
}

export const CATEGORY_LABEL: Record<Category, string> = {
  cultural: "文化遺産",
  natural: "自然遺産",
  mixed: "複合遺産",
};

/** Natural Earth の大陸名（英語）を日本語に */
export const CONTINENT_JA: Record<string, string> = {
  Asia: "アジア",
  Europe: "ヨーロッパ",
  Africa: "アフリカ",
  "North America": "北アメリカ",
  "South America": "南アメリカ",
  Oceania: "オセアニア",
  Antarctica: "南極",
  "Seven seas (open ocean)": "その他",
};

/** 絞り込みの「地域」 */
export const REGIONS = ["Asia", "Europe", "Africa", "North America", "South America", "Oceania"];

/** 国の名前（日本語。国境をまたぐ遺産は「・」でつなぐ） */
export function countryNames(site: { countryCodes: string[] }, h: Heritage): string {
  return site.countryCodes.map((c) => h.countryByCode.get(c)?.nameJa ?? c).join("・");
}

/** 遺産のある地域（大陸。英語の名前） */
export function regionsOf(site: { countryCodes: string[] }, h: Heritage): Set<string> {
  return new Set(site.countryCodes.map((c) => h.countryByCode.get(c)?.continent ?? "Seven seas (open ocean)"));
}

export type SiteFilter = {
  query: string;
  region: string;
  category: Category | "";
  /** スタンプの有無（yes：押した、no：まだ）。stamped と一緒に使う */
  stamp?: "" | "yes" | "no";
  stamped?: Set<number>;
};

/** 検索と絞り込み（FR-SITE-01）。名前（日本語・英語）と国の名前で探す。大文字小文字は区別しない。スタンプの有無でも絞り込める */
export function filterSites(h: Heritage, f: SiteFilter): SiteSummary[] {
  const q = f.query.trim().toLowerCase();
  return h.sites.filter(
    (s) =>
      (!q || `${s.nameJa ?? ""} ${s.nameEn} ${countryNames(s, h)} ${s.countryCodes.map((c) => h.countryByCode.get(c)?.nameEn ?? "").join(" ")}`
        .toLowerCase()
        .includes(q)) &&
      (!f.region || regionsOf(s, h).has(f.region)) &&
      (!f.category || s.category === f.category) &&
      (!f.stamp || (f.stamp === "yes") === (f.stamped?.has(s.id) ?? false)),
  );
}
