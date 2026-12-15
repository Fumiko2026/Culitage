"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useMemo } from "react";
import { PostCard } from "@/components/PostCard";
import { Card, LinkButton, PageHeader } from "@/components/ui";
import WorldMap from "@/components/WorldMap";
import { countryNames, siteName, useHeritage } from "@/lib/heritage";
import { stampedSiteIds, topicClearPost, useStore } from "@/lib/mock-store";
import { useBrigade } from "@/lib/use-brigade";

// 画面 3：旅団ホーム（お題、世界地図、スタンプ数、タイムライン。FR-MAP、FR-POST-04、FR-TEAM-06）
export default function BrigadeHome() {
  const brigade = useBrigade();
  const { state, userById } = useStore();
  const h = useHeritage();
  const router = useRouter();

  const posts = useMemo(
    () => state.posts.filter((p) => p.brigadeId === brigade.id).sort((a, b) => b.createdAt.localeCompare(a.createdAt)),
    [state.posts, brigade.id],
  );
  const stampedSites = useMemo(
    () => [...stampedSiteIds(state.posts, brigade.id)].map((id) => h.siteById.get(id)!).filter(Boolean),
    [state.posts, brigade.id, h],
  );
  const countries = useMemo(
    () => new Set(stampedSites.flatMap((s) => s.countries.map((c) => c.iso3!).filter(Boolean))),
    [stampedSites],
  );
  const topic = brigade.topic && h.siteById.get(brigade.topic.siteId);
  const cleared = topicClearPost(state.posts, brigade);

  return (
    <>
      <PageHeader title={`🚩 ${brigade.name}`} back="/brigades" />
      <main className="space-y-4 p-4">
        {/* お題 */}
        <Card className={`bg-gradient-to-br ${cleared ? "from-yellow-100 to-orange-100" : "from-orange-50 to-amber-50"}`}>
          {cleared ? (
            <p className="text-sm font-black text-orange-700">🎉 お題クリア！</p>
          ) : (
            <p className="text-xs font-bold text-orange-700">🍳 いまのお題</p>
          )}
          {topic ? (
            <>
              <Link href={`/brigades/${brigade.id}/sites/${topic.id}`} className="mt-1 block text-lg font-bold leading-snug">
                {siteName(topic)}
              </Link>
              <p className="text-sm text-stone-600">{countryNames(topic, h)}</p>
              {cleared ? (
                <p className="mt-1 text-xs text-stone-600">
                  {userById(cleared.authorId)?.displayName ?? "団員"}さんが「{cleared.dishName}」を作りました
                </p>
              ) : (
                <p className="mt-1 text-xs text-stone-500">{userById(brigade.topic!.setBy)?.displayName ?? "団員"}さんが決めました</p>
              )}
              <div className="mt-3 flex gap-2">
                {cleared ? (
                  <>
                    <LinkButton href={`/brigades/${brigade.id}/sites`} className="flex-1">
                      🔍 次のお題を選ぶ
                    </LinkButton>
                    <LinkButton href={`/brigades/${brigade.id}/sites/${topic.id}/new`} variant="secondary">
                      わたしも作る
                    </LinkButton>
                  </>
                ) : (
                  <>
                    <LinkButton href={`/brigades/${brigade.id}/sites/${topic.id}/new`} className="flex-1">
                      📷 この料理を投稿
                    </LinkButton>
                    <LinkButton href={`/brigades/${brigade.id}/sites`} variant="secondary">
                      変える
                    </LinkButton>
                  </>
                )}
              </div>
            </>
          ) : (
            <>
              <p className="mt-1 text-sm text-stone-600">まだお題がありません。次に作る世界遺産を選びましょう。</p>
              <LinkButton href={`/brigades/${brigade.id}/sites`} className="mt-3">
                🔍 お題を選ぶ
              </LinkButton>
            </>
          )}
        </Card>

        {/* スタンプと地図 */}
        <section className="space-y-2">
          <div className="flex items-end justify-between">
            <h2 className="font-bold">🗺️ 旅団の世界地図</h2>
            <p className="text-sm text-stone-600">
              スタンプ <b className="text-xl text-orange-700">{stampedSites.length}</b> / {h.sites.length.toLocaleString()}・
              <b className="text-xl text-orange-700">{countries.size}</b> か国
            </p>
          </div>
          <WorldMap
            sites={stampedSites}
            colorCountries={countries}
            fitToSites
            onSiteClick={(s) => router.push(`/brigades/${brigade.id}/sites/${s.id}`)}
          />
        </section>

        {/* タイムライン */}
        <section className="space-y-3">
          <h2 className="font-bold">🍽️ タイムライン</h2>
          {posts.length === 0 && <Card className="text-sm text-stone-600">まだ投稿がありません。最初の一皿を作りましょう！</Card>}
          {posts.map((p) => (
            <PostCard key={p.id} post={p} brigade={brigade} />
          ))}
        </section>
      </main>
    </>
  );
}
