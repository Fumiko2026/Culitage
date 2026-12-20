"use client";

import { useRouter } from "next/navigation";
import { useMemo } from "react";
import { Timeline } from "@/components/Timeline";
import { TopicCard } from "@/components/TopicCard";
import { Card, LinkButton, PageHeader } from "@/components/ui";
import { WorldMap } from "@/components/WorldMap";
import { useBrigade } from "@/lib/brigade-context";
import { countryNames, useHeritage } from "@/lib/heritage";
import { useStamps } from "@/lib/stamps";

// 画面 3：旅団ホーム（お題とお題クリア、世界地図とスタンプ、タイムライン。FR-TEAM-06、07、FR-MAP、FR-POST-04）
export default function BrigadeHome() {
  const { brigade, reload } = useBrigade();
  const { heritage: h } = useHeritage();
  const { stamps, reload: reloadStamps } = useStamps(brigade.id);
  const router = useRouter();
  const topic = brigade.topic;

  // 地図のピン：スタンプのある遺産（FR-MAP-02）
  const pins = useMemo(
    () =>
      h && stamps
        ? stamps.stamps.flatMap((st) => {
            const s = h.siteById.get(st.siteId);
            return s ? [{ id: s.id, name: s.nameJa ?? s.nameEn, latitude: s.latitude, longitude: s.longitude }] : [];
          })
        : [],
    [h, stamps],
  );
  return (
    <>
      <PageHeader title={`🚩 ${brigade.name}`} back="/brigades" />
      <main className="space-y-4 p-4">
        <TopicCard
          brigadeId={brigade.id}
          topic={topic}
          countryNames={topic && h ? countryNames(h.siteById.get(topic.site.id) ?? { countryCodes: [] }, h) : undefined}
        />

        <section className="space-y-2">
          <div className="flex items-end justify-between gap-2">
            <h2 className="font-bold">🗺️ 旅団の世界地図</h2>
            {stamps && (
              <p className="text-right text-sm text-stone-600">
                スタンプ <b className="text-xl text-orange-700">{stamps.stampCount}</b> / {stamps.totalSites.toLocaleString()}・
                <b className="text-xl text-orange-700">{stamps.countryCount}</b> か国
              </p>
            )}
          </div>
          <WorldMap
            label={`旅団の世界地図。スタンプ ${stamps?.stampCount ?? 0} 個、${stamps?.countryCount ?? 0} か国`}
            sites={pins}
            colorCountries={stamps?.countryCodes ?? []}
            fitToSites
            onSiteClick={(siteId) => router.push(`/brigades/${brigade.id}/sites/${siteId}`)}
          />
          <p className="text-xs text-stone-500">
            ピンを押すと、その遺産の投稿が見られます。団員 {brigade.memberCount} 人
          </p>
        </section>

        <section className="space-y-3">
          <h2 className="font-bold">🍽️ タイムライン</h2>
          <Timeline
            brigadeId={brigade.id}
            onChanged={() => {
              void reload();
              void reloadStamps();
            }}
            empty={
              <>
                まだ投稿がありません。「🔍 遺産を探す」から世界遺産をえらんで、その遺産がある国の料理を作ってみましょう！
              </>
            }
          />
        </section>

        {brigade.memberCount === 1 && (
          <Card className="space-y-2 text-center">
            <p className="text-sm text-stone-700">仲間を招待して、一緒に世界のごはんを作りましょう</p>
            <LinkButton href={`/brigades/${brigade.id}/settings`}>仲間を招待する</LinkButton>
          </Card>
        )}
      </main>
    </>
  );
}
