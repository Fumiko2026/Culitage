"use client";

import { RequireLogin } from "@/components/RequireLogin";
import { Avatar, Card, LinkButton } from "@/components/ui";
import { useAuth } from "@/lib/auth";

// ホーム。旅団（Phase 7 の手順 2）を作ったら、ここは旅団一覧になる
function Home() {
  const { me } = useAuth();
  if (!me) return null;
  return (
    <main className="flex min-h-dvh flex-col justify-center gap-6 p-6">
      <div className="text-center">
        <p className="text-5xl" aria-hidden>
          🍲🌏
        </p>
        <h1 className="mt-3 text-2xl font-bold text-orange-800">世界遺産ごはん旅団</h1>
      </div>
      <Card className="flex items-center gap-3">
        <Avatar user={me} size={48} />
        <p className="text-stone-700">
          ようこそ、<b>{me.displayName}</b> さん
        </p>
      </Card>
      <p className="rounded-xl bg-orange-50 p-3 text-center text-sm text-orange-800">
        旅団の機能は、ただいま準備中です
      </p>
      <LinkButton href="/profile" variant="secondary">
        プロフィール
      </LinkButton>
    </main>
  );
}

export default function HomePage() {
  return (
    <RequireLogin>
      <Home />
    </RequireLogin>
  );
}
