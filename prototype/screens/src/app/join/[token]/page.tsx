"use client";

import { useParams, useRouter } from "next/navigation";
import { useState } from "react";
import { RequireLogin } from "@/components/RequireLogin";
import { Button, Card, ErrorText, LinkButton } from "@/components/ui";
import { useStore } from "@/lib/mock-store";

// 招待リンクを開いたとき（FR-TEAM-03。ログインしていなければ、ログインのあとに戻ってくる）
function Join() {
  const { token } = useParams<{ token: string }>();
  const { me, findInvite, joinByInvite } = useStore();
  const router = useRouter();
  const [error, setError] = useState("");
  const found = findInvite(token);

  if (!found || !found.valid) {
    return (
      <Card className="space-y-3 text-center">
        <p className="text-4xl">⌛</p>
        <p className="text-sm">この招待リンクは無効か、期限（7 日）が切れています。仲間に新しいリンクをもらってください。</p>
        <LinkButton href="/brigades" variant="secondary">
          旅団一覧へ
        </LinkButton>
      </Card>
    );
  }

  const already = found.brigade.memberIds.includes(me!.id);
  return (
    <Card className="space-y-3 text-center">
      <p className="text-5xl">🚩</p>
      <p className="text-sm text-stone-600">旅団に招待されています</p>
      <h1 className="text-xl font-black">{found.brigade.name}</h1>
      <p className="text-sm text-stone-600">団員 {found.brigade.memberIds.length} 人</p>
      <ErrorText>{error}</ErrorText>
      <Button
        className="w-full"
        onClick={() => {
          const r = joinByInvite(token);
          if (!r.ok) return setError(r.error);
          router.replace(`/brigades/${r.brigadeId}`);
        }}
      >
        {already ? "旅団を開く（参加済み）" : "旅団に参加する"}
      </Button>
    </Card>
  );
}

export default function JoinPage() {
  return (
    <RequireLogin>
      <main className="flex min-h-dvh flex-col justify-center p-6">
        <Join />
      </main>
    </RequireLogin>
  );
}
