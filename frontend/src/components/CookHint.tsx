// 何を作ればよいかのヒント（FR-SITE-05。2026-12-20 決定）。遺産そのものの料理でなくてよく、
// その遺産がある国・地域の料理なら何でもよい。料理を探すリンクを出す（外部の本文は載せない。リンクだけ）

type Country = { code: string; nameJa: string };

/** Wikipedia で「〇〇 料理」を探す URL */
export function wikipediaSearchUrl(countryName: string): string {
  return `https://ja.wikipedia.org/w/index.php?search=${encodeURIComponent(`${countryName} 料理`)}`;
}

/** レシピサイト（クックパッド）で「〇〇 料理」を探す URL */
export function recipeSearchUrl(countryName: string): string {
  return `https://cookpad.com/jp/search/${encodeURIComponent(`${countryName} 料理`)}`;
}

export function CookHint({ countries, compact = false }: { countries: Country[]; compact?: boolean }) {
  if (countries.length === 0) return null;
  const names = countries.map((c) => c.nameJa).join("・");
  return (
    <div className="space-y-2 rounded-2xl border border-orange-200 bg-orange-50 p-3">
      <p className="text-sm font-bold text-orange-800">🍳 {names}の料理を作ろう</p>
      <p className="text-xs text-stone-600">
        この遺産がある国・地域の料理なら、何でも OK です（遺産そのものの料理でなくてかまいません）
      </p>
      {!compact && (
        <ul className="space-y-1 text-sm">
          {countries.map((c) => (
            <li key={c.code} className="flex flex-wrap gap-x-3 gap-y-1">
              <a href={wikipediaSearchUrl(c.nameJa)} target="_blank" rel="noopener noreferrer" className="font-bold text-orange-700 underline">
                📖 {c.nameJa}の料理を調べる（Wikipedia）↗
              </a>
              <a href={recipeSearchUrl(c.nameJa)} target="_blank" rel="noopener noreferrer" className="font-bold text-orange-700 underline">
                🔍 レシピを探す（クックパッド）↗
              </a>
            </li>
          ))}
        </ul>
      )}
    </div>
  );
}
