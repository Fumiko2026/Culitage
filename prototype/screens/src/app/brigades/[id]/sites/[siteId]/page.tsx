"use client";

import { useParams } from "next/navigation";
import { useMemo } from "react";
import { PostCard } from "@/components/PostCard";
import { Button, Card, LinkButton, PageHeader } from "@/components/ui";
import WorldMap from "@/components/WorldMap";
import { CATEGORY_LABEL, countryNames, siteName, useHeritage } from "@/lib/heritage";
import { useStore } from "@/lib/mock-store";
import { useBrigade } from "@/lib/use-brigade";

// 画面 5：世界遺産の詳細（遺産の情報、公式リンク、旅団の投稿一覧。FR-SITE-02、04）
export default function SiteDetail() {
  const { siteId } = useParams<{ siteId: string }>();
  const brigade = useBrigade();
  const { state, setTopic } = useStore();
  const h = useHeritage();
  const site = h.siteById.get(Number(siteId));

  const posts = useMemo(
    () =>
      state.posts
        .filter((p) => p.brigadeId === brigade.id && p.siteId === Number(siteId))
        .sort((a, b) => b.createdAt.localeCompare(a.createdAt)),
    [state.posts, brigade.id, siteId],
  );
  const mapSites = useMemo(() => (site ? [site] : []), [site]);
  const mapCountries = useMemo(() => new Set(site?.countries.map((c) => c.iso3!).filter(Boolean)), [site]);

  if (!site) {
    return (
      <>
        <PageHeader title="世界遺産" back={`/brigades/${brigade.id}/sites`} />
        <p className="p-6 text-sm">この世界遺産は見つかりませんでした。</p>
      </>
    );
  }

  const isTopic = brigade.topic?.siteId === site.id;

  return (
    <>
      <PageHeader title={siteName(site)} back={`/brigades/${brigade.id}/sites`} />
      <main className="space-y-4 p-4">
        <Card className="space-y-2">
          <div className="flex flex-wrap items-center gap-2">
            {site.category && (
              <span className="rounded-full bg-amber-100 px-2 py-0.5 text-xs font-bold text-amber-800">{CATEGORY_LABEL[site.category]}</span>
            )}
            {posts.length > 0 && <span className="rounded-full bg-orange-600 px-2 py-0.5 text-xs font-bold text-white">🍽️ スタンプ済み</span>}
            {isTopic && <span className="rounded-full bg-orange-100 px-2 py-0.5 text-xs font-bold text-orange-700">いまのお題</span>}
          </div>
          <h2 className="text-xl font-black leading-snug">{siteName(site)}</h2>
          {site.name_ja && site.name_en && <p className="text-sm text-stone-500">{site.name_en}</p>}
          <dl className="grid grid-cols-[4.5rem_1fr] gap-y-1 text-sm">
            <dt className="text-stone-500">国</dt>
            <dd>{countryNames(site, h)}</dd>
            <dt className="text-stone-500">登録年</dt>
            <dd>{site.year ? `${site.year} 年` : "—"}</dd>
          </dl>
          <div className="flex flex-wrap gap-x-4 gap-y-1 pt-1 text-sm font-bold text-orange-700">
            <a href={site.unesco_url} target="_blank" rel="noopener noreferrer" className="underline">
              ユネスコ公式ページ ↗
            </a>
            {(site.wikipedia_ja || site.wikipedia_en) && (
              <a href={(site.wikipedia_ja || site.wikipedia_en)!} target="_blank" rel="noopener noreferrer" className="underline">
                Wikipedia ↗
              </a>
            )}
          </div>
        </Card>

        {site.lat != null && site.lon != null ? (
          <WorldMap sites={mapSites} colorCountries={mapCountries} center={[site.lat, site.lon]} zoom={4} className="h-48" />
        ) : (
          <p className="text-xs text-stone-500">この遺産は位置のデータがないため、地図にピンを立てられません。</p>
        )}

        <div className="flex gap-2">
          <LinkButton href={`/brigades/${brigade.id}/sites/${site.id}/new`} className="flex-1">
            📷 この遺産の料理を投稿
          </LinkButton>
          {!isTopic && (
            <Button variant="secondary" onClick={() => setTopic(brigade.id, site.id)}>
              お題にする
            </Button>
          )}
        </div>

        <section className="space-y-3">
          <h3 className="font-bold">🍽️ 旅団の投稿（{posts.length}）</h3>
          {posts.length === 0 && <Card className="text-sm text-stone-600">まだ投稿がありません。この土地の料理を作ってスタンプを押しましょう！</Card>}
          {posts.map((p) => (
            <PostCard key={p.id} post={p} brigade={brigade} showSite={false} />
          ))}
        </section>

        <p className="text-center text-[10px] text-stone-400">遺産のデータ：Wikidata（CC0）</p>
      </main>
    </>
  );
}
