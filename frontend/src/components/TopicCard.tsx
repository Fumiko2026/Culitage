import Link from "next/link";
import type { Topic } from "@/lib/brigades";
import { SiteName } from "./SiteName";
import { Card, LinkButton } from "./ui";

// 旅団ホームのお題（FR-TEAM-06）とお題クリア（FR-TEAM-07）
export function TopicCard({
  brigadeId,
  topic,
  countryNames,
}: {
  brigadeId: string;
  topic: Topic | null;
  /** お題の遺産がある国の名前（「〇〇の料理を作ろう」に使う。2026-12-20 決定） */
  countryNames?: string;
}) {
  return (
    <Card className={`bg-gradient-to-br ${topic?.clearedBy ? "from-yellow-100 to-orange-100" : "from-orange-50 to-amber-50"}`}>
      {topic?.clearedBy ? (
        <p className="text-sm font-black text-orange-700">🎉 お題クリア！</p>
      ) : (
        <p className="text-xs font-bold text-orange-700">🍳 いまのお題</p>
      )}
      {topic ? (
        <>
          <Link href={`/brigades/${brigadeId}/sites/${topic.site.id}`} className="mt-1 block text-lg font-bold leading-snug">
            <SiteName site={topic.site} />
          </Link>
          {topic.clearedBy ? (
            <p className="mt-1 text-xs text-stone-600">
              {topic.clearedBy.author.displayName}さんが「{topic.clearedBy.dishName}」を作りました
            </p>
          ) : (
            // 決めた人が旅団を抜けたら、名前は出さない（2026-12-16 決定）
            topic.setBy && <p className="mt-1 text-xs text-stone-500">{topic.setBy.displayName}さんが決めました</p>
          )}
          {!topic.clearedBy && countryNames && (
            <p className="mt-1 text-sm text-orange-800">🍳 {countryNames}の料理を作ろう</p>
          )}
          <div className="mt-3 flex gap-2">
            {topic.clearedBy ? (
              <>
                <LinkButton href={`/brigades/${brigadeId}/sites`} className="flex-1">
                  🔍 次のお題を選ぶ
                </LinkButton>
                <LinkButton href={`/brigades/${brigadeId}/sites/${topic.site.id}/new`} variant="secondary">
                  わたしも作る
                </LinkButton>
              </>
            ) : (
              <>
                <LinkButton href={`/brigades/${brigadeId}/sites/${topic.site.id}/new`} className="flex-1">
                  📷 この料理を投稿
                </LinkButton>
                <LinkButton href={`/brigades/${brigadeId}/sites`} variant="secondary">
                  変える
                </LinkButton>
              </>
            )}
          </div>
        </>
      ) : (
        <>
          <p className="mt-1 text-sm text-stone-600">まだお題がありません。次に作る世界遺産を選びましょう。</p>
          <LinkButton href={`/brigades/${brigadeId}/sites`} className="mt-3">
            🔍 お題を選ぶ
          </LinkButton>
        </>
      )}
    </Card>
  );
}
