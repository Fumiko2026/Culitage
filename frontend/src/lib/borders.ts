"use client";

// 国境（Natural Earth 50m を mapshaper で 5% に簡単にしたもの。約 140KB。docs/requirements.md の 7.2 節）。
// 静的ファイル（public/data/countries.geojson）から 1 回だけ読む

export type CountryProps = { ISO_A3_EH: string; ADM0_A3: string; NAME_JA: string; NAME_EN: string; CONTINENT: string };
export type Borders = GeoJSON.FeatureCollection<GeoJSON.Geometry, CountryProps>;

let bordersPromise: Promise<Borders> | null = null;

export function loadBorders(): Promise<Borders> {
  bordersPromise ??= fetch("/data/countries.geojson").then(
    (r) => {
      if (!r.ok) throw new Error("国境のデータを読めませんでした");
      return r.json() as Promise<Borders>;
    },
    (e) => {
      bordersPromise = null;
      throw e;
    },
  );
  return bordersPromise;
}

/** Natural Earth の国コード。ISO_A3_EH が -99 の国（フランスなど）は ADM0_A3 を使う（docs/prototype-results.md） */
export function countryCode(p: CountryProps): string {
  return p.ISO_A3_EH !== "-99" ? p.ISO_A3_EH : p.ADM0_A3;
}
