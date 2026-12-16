"use client";

import Link from "next/link";
import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { RequireLogin } from "@/components/RequireLogin";
import { SiteName } from "@/components/SiteName";
import { Avatar, Button, Card, ErrorText, Field, inputClass, PageHeader } from "@/components/ui";
import { failure, useAuth } from "@/lib/auth";
import { brigadesApi, type BrigadeSummary } from "@/lib/brigades";

// 画面 2：旅団一覧（所属している旅団、旅団の作成。FR-TEAM-01）
function BrigadeList() {
  const { me } = useAuth();
  const router = useRouter();
  const [brigades, setBrigades] = useState<BrigadeSummary[] | null>(null);
  const [loadError, setLoadError] = useState("");
  const [creating, setCreating] = useState(false);
  const [name, setName] = useState("");
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);

  useEffect(() => {
    brigadesApi.list().then(setBrigades, (e) => setLoadError(failure(e).error));
  }, []);

  async function create(e: React.FormEvent) {
    e.preventDefault();
    setSending(true);
    try {
      const b = await brigadesApi.create(name);
      router.push(`/brigades/${b.id}`);
    } catch (err) {
      const f = failure(err);
      setError(f.fieldErrors.name ?? f.error);
      setSending(false);
    }
  }

  if (!me) return null;
  return (
    <>
      <PageHeader
        title="わたしの旅団"
        right={
          <Link href="/profile" aria-label="プロフィール">
            <Avatar user={me} size={32} />
          </Link>
        }
      />
      <main className="space-y-3 p-4">
        <ErrorText>{loadError}</ErrorText>
        {brigades === null && !loadError && <p className="text-center text-sm text-stone-500">読み込み中…</p>}
        {brigades?.length === 0 && (
          <Card className="text-center text-sm text-stone-600">
            まだ旅団に入っていません。旅団を作るか、仲間から招待リンクをもらいましょう。
          </Card>
        )}
        {brigades?.map((b) => (
          <Link key={b.id} href={`/brigades/${b.id}`} className="block">
            <Card className="transition hover:border-orange-300">
              <div className="flex items-center gap-2">
                <h2 className="flex-1 text-lg font-bold">🚩 {b.name}</h2>
                {b.myRole === "leader" && (
                  <span className="rounded-full bg-orange-100 px-2 py-0.5 text-xs font-bold text-orange-700">団長</span>
                )}
              </div>
              <p className="mt-1 text-sm text-stone-600">
                団員 {b.memberCount} 人・スタンプ <b className="text-orange-700">{b.stampCount}</b> 個
              </p>
              {b.topicSite && (
                <p className="mt-1 truncate text-sm text-stone-600">
                  いまのお題：<SiteName site={b.topicSite} />
                </p>
              )}
            </Card>
          </Link>
        ))}

        {creating ? (
          <Card>
            <form onSubmit={create} className="space-y-3">
              <Field label="新しい旅団の名前" hint="30 文字まで">
                <input className={inputClass} value={name} onChange={(e) => setName(e.target.value)} maxLength={30} autoFocus required />
              </Field>
              <ErrorText>{error}</ErrorText>
              <div className="flex gap-2">
                <Button type="button" variant="secondary" className="flex-1" onClick={() => setCreating(false)}>
                  やめる
                </Button>
                <Button type="submit" className="flex-1" disabled={sending}>
                  旅団を作る
                </Button>
              </div>
            </form>
          </Card>
        ) : (
          brigades !== null && (
            <Button variant="secondary" className="w-full" onClick={() => setCreating(true)}>
              ＋ 旅団を作る
            </Button>
          )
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

