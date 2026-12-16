"use client";

import Link from "next/link";
import { useDeferredValue, useMemo, useState } from "react";
import { SiteName } from "@/components/SiteName";
import { ErrorText, inputClass, Loading, PageHeader } from "@/components/ui";
import { failure } from "@/lib/auth";
import { useBrigade } from "@/lib/brigade-context";
import {
  CATEGORY_LABEL,
  CONTINENT_JA,
  countryNames,
  filterSites,
  REGIONS,
  useHeritage,
  type Category,
} from "@/lib/heritage";
import { useStamps } from "@/lib/stamps";

const PAGE = 40;

// 画面 4：世界遺産を探す（名前・国・地域・区分・スタンプの有無で検索と絞り込み。FR-SITE-01）
export default function SitesPage() {
  const { brigade } = useBrigade();
  const { heritage: h, error } = useHeritage();
  const [q, setQ] = useState("");
  const [region, setRegion] = useState("");
  const [category, setCategory] = useState<Category | "">("");
  const [stamp, setStamp] = useState<"" | "yes" | "no">("");
  const { stamps } = useStamps(brigade.id);
  const stamped = useMemo(() => new Set(stamps?.stamps.map((s) => s.siteId) ?? []), [stamps]);
  const [limit, setLimit] = useState(PAGE);
  // 入力のたびに 1,273 件を絞り込むので、入力を優先し、絞り込みは少し遅れてよい
  const query = useDeferredValue(q);

  const results = useMemo(
    () => (h ? filterSites(h, { query, region, category, stamp, stamped }) : []),
    [h, query, region, category, stamp, stamped],
  );
  const select = "rounded-lg border border-stone-300 bg-white px-2 py-1.5 text-sm";

  return (
    <>
      <PageHeader title="世界遺産を探す" back={`/brigades/${brigade.id}`} />
      <main className="space-y-3 p-4">
        <input
          className={inputClass}
          type="search"
          aria-label="名前や国で探す"
          placeholder="🔍 名前や国で探す（例：京都、ローマ、Peru）"
          value={q}
          onChange={(e) => {
            setQ(e.target.value);
            setLimit(PAGE);
          }}
        />
        <div className="flex flex-wrap gap-2">
          <select
            className={select}
            value={region}
            onChange={(e) => {
              setRegion(e.target.value);
              setLimit(PAGE);
            }}
            aria-label="地域"
          >
            <option value="">すべての地域</option>
            {REGIONS.map((r) => (
              <option key={r} value={r}>
                {CONTINENT_JA[r]}
              </option>
            ))}
          </select>
          <select
            className={select}
            value={category}
            onChange={(e) => {
              setCategory(e.target.value as Category | "");
              setLimit(PAGE);
            }}
            aria-label="区分"
          >
            <option value="">すべての区分</option>
            {(Object.keys(CATEGORY_LABEL) as Category[]).map((c) => (
              <option key={c} value={c}>
                {CATEGORY_LABEL[c]}
              </option>
            ))}
          </select>
          <select
            className={select}
            value={stamp}
            onChange={(e) => {
              setStamp(e.target.value as "" | "yes" | "no");
              setLimit(PAGE);
            }}
            aria-label="スタンプ"
          >
            <option value="">スタンプ：すべて</option>
            <option value="no">まだ</option>
            <option value="yes">押した</option>
          </select>
        </div>

        {error ? <ErrorText>{failure(error).error}</ErrorText> : null}
        {!h && !error && <Loading />}
        {h && (
          <>
            <p className="text-xs text-stone-500" aria-live="polite">
              {results.length.toLocaleString()} 件
            </p>
            <ul className="divide-y divide-amber-100 overflow-hidden rounded-2xl border border-amber-100 bg-white">
              {results.slice(0, limit).map((s) => (
                <li key={s.id}>
                  <Link
                    href={`/brigades/${brigade.id}/sites/${s.id}`}
                    className="flex items-center gap-3 px-3 py-2.5 hover:bg-amber-50"
                  >
                    <span className="text-xl" aria-hidden>
                      {stamped.has(s.id) ? "🍽️" : s.category === "natural" ? "🌿" : s.category === "mixed" ? "⛰️" : "🏛️"}
                    </span>
                    <span className="min-w-0 flex-1">
                      <span className="block truncate text-sm font-bold">
                        <SiteName site={s} />
                      </span>
                      <span className="block truncate text-xs text-stone-500">
                        {countryNames(s, h)}
                        {s.inscribedYear && `・${s.inscribedYear} 年`}
                      </span>
                    </span>
                    {brigade.topic?.site.id === s.id && (
                      <span className="rounded-full bg-orange-100 px-2 text-xs font-bold text-orange-700">お題</span>
                    )}
                  </Link>
                </li>
              ))}
            </ul>
            {results.length > limit && (
              <button onClick={() => setLimit(limit + PAGE)} className="w-full py-2 text-sm font-bold text-orange-700">
                もっと見る（あと {(results.length - limit).toLocaleString()} 件）
              </button>
            )}
            <p className="text-center text-[10px] text-stone-400">{h.attribution}</p>
          </>
        )}
      </main>
    </>
  );
}
