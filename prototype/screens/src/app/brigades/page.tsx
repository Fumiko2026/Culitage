"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useState } from "react";
import { RequireLogin } from "@/components/RequireLogin";
import { Avatar, Button, Card, ErrorText, inputClass, PageHeader } from "@/components/ui";
import { siteName, useHeritage } from "@/lib/heritage";
import { stampedSiteIds, useStore } from "@/lib/mock-store";

// 画面 2：旅団一覧（所属している旅団、旅団の作成。FR-TEAM-01）
function BrigadeList() {
  const { me, state, createBrigade } = useStore();
  const h = useHeritage();
  const router = useRouter();
  const [creating, setCreating] = useState(false);
  const [name, setName] = useState("");
  const [error, setError] = useState("");
  const mine = state.brigades.filter((b) => b.memberIds.includes(me!.id));

  function create(e: React.FormEvent) {
    e.preventDefault();
    if (!name.trim()) return setError("旅団名を入れてください");
    router.push(`/brigades/${createBrigade(name)}`);
  }

  return (
    <>
      <PageHeader
        title="わたしの旅団"
        right={
          <Link href="/profile" aria-label="プロフィール">
            <Avatar user={me!} size={32} />
          </Link>
        }
      />
      <main className="space-y-3 p-4">
        {mine.length === 0 && (
          <Card className="text-center text-sm text-stone-600">
            まだ旅団に入っていません。旅団を作るか、仲間から招待リンクをもらいましょう。
          </Card>
        )}
        {mine.map((b) => {
          const stamps = stampedSiteIds(state.posts, b.id).size;
          const topic = b.topic && h.siteById.get(b.topic.siteId);
          return (
            <Link key={b.id} href={`/brigades/${b.id}`} className="block">
              <Card className="transition hover:border-orange-300">
                <div className="flex items-center gap-2">
                  <h2 className="flex-1 text-lg font-bold">🚩 {b.name}</h2>
                  {b.leaderId === me!.id && <span className="rounded-full bg-orange-100 px-2 py-0.5 text-xs font-bold text-orange-700">団長</span>}
                </div>
                <p className="mt-1 text-sm text-stone-600">
                  団員 {b.memberIds.length} 人・スタンプ <b className="text-orange-700">{stamps}</b> 個
                </p>
                {topic && <p className="mt-1 truncate text-sm text-stone-600">いまのお題：{siteName(topic)}</p>}
              </Card>
            </Link>
          );
        })}

        {creating ? (
          <Card>
            <form onSubmit={create} className="space-y-3">
              <label className="block text-sm font-bold">
                新しい旅団の名前
                <input className={`${inputClass} mt-1`} value={name} onChange={(e) => setName(e.target.value)} maxLength={30} autoFocus />
              </label>
              <ErrorText>{error}</ErrorText>
              <div className="flex gap-2">
                <Button type="button" variant="secondary" className="flex-1" onClick={() => setCreating(false)}>
                  やめる
                </Button>
                <Button type="submit" className="flex-1">
                  旅団を作る
                </Button>
              </div>
            </form>
          </Card>
        ) : (
          <Button variant="secondary" className="w-full" onClick={() => setCreating(true)}>
            ＋ 旅団を作る
          </Button>
        )}
      </main>
    </>
  );
}

export default function BrigadesPage() {
  return (
    <RequireLogin>
      <BrigadeList />
    </RequireLogin>
  );
}
