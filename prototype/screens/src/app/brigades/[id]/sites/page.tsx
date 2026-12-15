"use client";

import Link from "next/link";
import { useDeferredValue, useMemo, useState } from "react";
import { inputClass, PageHeader } from "@/components/ui";
import { CATEGORY_LABEL, CONTINENTS, continentsOf, countryNames, siteName, useHeritage } from "@/lib/heritage";
import { stampedSiteIds, useStore } from "@/lib/mock-store";
import type { Category } from "@/lib/types";
import { useBrigade } from "@/lib/use-brigade";

const PAGE = 40;

// 画面 4：世界遺産を探す（名前・国・地域・区分で検索と絞り込み。FR-SITE-01）
export default function SitesPage() {
  const brigade = useBrigade();
  const { state } = useStore();
  const h = useHeritage();
  const [q, setQ] = useState("");
  const [continent, setContinent] = useState("");
  const [category, setCategory] = useState<Category | "">("");
  const [stamp, setStamp] = useState<"" | "yes" | "no">("");
  const [limit, setLimit] = useState(PAGE);
  const query = useDeferredValue(q.trim().toLowerCase());
  const stamped = useMemo(() => stampedSiteIds(state.posts, brigade.id), [state.posts, brigade.id]);

  // 検索用の文字列（日本語名、英語名、国名）を先に作っておく
  const index = useMemo(
    () => h.sites.map((s) => ({ s, text: `${s.name_ja ?? ""} ${s.name_en ?? ""} ${countryNames(s, h)}`.toLowerCase() })),
    [h],
  );

  const results = useMemo(
    () =>
      index
        .filter(
          ({ s, text }) =>
            (!query || text.includes(query)) &&
            (!continent || continentsOf(s, h).has(continent)) &&
            (!category || s.category === category) &&
            (!stamp || (stamp === "yes") === stamped.has(s.id)),
        )
        .map(({ s }) => s),
    [index, query, continent, category, stamp, stamped, h],
  );

  const select = "rounded-lg border border-stone-300 bg-white px-2 py-1.5 text-sm";

  return (
    <>
      <PageHeader title="世界遺産を探す" back={`/brigades/${brigade.id}`} />
      <main className="space-y-3 p-4">
        <input
          className={inputClass}
          type="search"
          placeholder="🔍 名前や国で探す（例：京都、ローマ、Peru）"
          value={q}
          onChange={(e) => {
            setQ(e.target.value);
            setLimit(PAGE);
          }}
        />
        <div className="flex flex-wrap gap-2">
          <select className={select} value={continent} onChange={(e) => setContinent(e.target.value)} aria-label="地域">
            <option value="">すべての地域</option>
            {CONTINENTS.map((c) => (
              <option key={c}>{c}</option>
            ))}
          </select>
          <select className={select} value={category} onChange={(e) => setCategory(e.target.value as Category | "")} aria-label="区分">
            <option value="">すべての区分</option>
            {(Object.keys(CATEGORY_LABEL) as Category[]).map((c) => (
              <option key={c} value={c}>
                {CATEGORY_LABEL[c]}
              </option>
            ))}
          </select>
          <select className={select} value={stamp} onChange={(e) => setStamp(e.target.value as "" | "yes" | "no")} aria-label="スタンプ">
            <option value="">スタンプ：すべて</option>
            <option value="no">まだ</option>
            <option value="yes">押した</option>
          </select>
        </div>
        <p className="text-xs text-stone-500">{results.length.toLocaleString()} 件</p>

        <ul className="divide-y divide-amber-100 overflow-hidden rounded-2xl border border-amber-100 bg-white">
          {results.slice(0, limit).map((s) => (
            <li key={s.id}>
              <Link href={`/brigades/${brigade.id}/sites/${s.id}`} className="flex items-center gap-3 px-3 py-2.5 hover:bg-amber-50">
                <span className="text-xl">{stamped.has(s.id) ? "🍽️" : s.category === "natural" ? "🌿" : s.category === "mixed" ? "⛰️" : "🏛️"}</span>
                <span className="min-w-0 flex-1">
                  <span className="block truncate text-sm font-bold">{siteName(s)}</span>
                  <span className="block truncate text-xs text-stone-500">
                    {countryNames(s, h)}
                    {s.year && `・${s.year} 年`}
                  </span>
                </span>
                {brigade.topic?.siteId === s.id && <span className="rounded-full bg-orange-100 px-2 text-xs font-bold text-orange-700">お題</span>}
              </Link>
            </li>
          ))}
        </ul>
        {results.length > limit && (
          <button onClick={() => setLimit(limit + PAGE)} className="w-full py-2 text-sm font-bold text-orange-700">
            もっと見る（あと {results.length - limit} 件）
          </button>
        )}
      </main>
    </>
  );
}
