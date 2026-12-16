"use client";

import { SiteName } from "@/components/SiteName";
import { Timeline } from "@/components/Timeline";
import { Card, LinkButton, PageHeader } from "@/components/ui";
import { useBrigade } from "@/lib/brigade-context";

// 画面 3：旅団ホーム（お題、タイムライン。FR-POST-04）。お題を決める（手順 6）、世界地図とスタンプ（手順 5）は、それぞれの手順で足す
export default function BrigadeHome() {
  const { brigade, reload } = useBrigade();
  const topic = brigade.topic;
  return (
    <>
      <PageHeader title={`🚩 ${brigade.name}`} back="/brigades" />
      <main className="space-y-4 p-4">
        <Card className="bg-gradient-to-br from-orange-50 to-amber-50">
          {topic?.clearedBy ? (
            <p className="text-sm font-black text-orange-700">🎉 お題クリア！</p>
          ) : (
            <p className="text-xs font-bold text-orange-700">🍳 いまのお題</p>
          )}
          {topic ? (
            <>
              <p className="mt-1 text-lg font-bold leading-snug">
                <SiteName site={topic.site} />
              </p>
              {topic.clearedBy ? (
                <p className="mt-1 text-xs text-stone-600">
                  {topic.clearedBy.author.displayName}さんが「{topic.clearedBy.dishName}」を作りました
                </p>
              ) : (
                topic.setBy && <p className="mt-1 text-xs text-stone-500">{topic.setBy.displayName}さんが決めました</p>
              )}
            </>
          ) : (
            <p className="mt-1 text-sm text-stone-600">まだお題がありません。お題の機能は、もうすぐ使えるようになります。</p>
          )}
        </Card>

        <Card className="space-y-1 text-center">
          <p className="text-4xl" aria-hidden>
            🗺️
          </p>
          <p className="text-sm text-stone-600">団員 {brigade.memberCount} 人</p>
          <p className="text-xs text-stone-500">世界地図は、ただいま準備中です</p>
        </Card>

        <section className="space-y-3">
          <h2 className="font-bold">🍽️ タイムライン</h2>
          <Timeline
            brigadeId={brigade.id}
            onChanged={() => void reload()}
            empty={
              <>
                まだ投稿がありません。「🔍 遺産を探す」から世界遺産をえらんで、その土地の料理を作ってみましょう！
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
