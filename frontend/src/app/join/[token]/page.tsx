"use client";

import { useParams, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { RequireLogin } from "@/components/RequireLogin";
import { Button, Card, ErrorText, LinkButton, Loading } from "@/components/ui";
import { ApiError } from "@/lib/api";
import { failure } from "@/lib/auth";
import { brigadesApi, type InvitePreview } from "@/lib/brigades";

// 画面 9：招待リンクを開いたとき（FR-TEAM-03。ログインしていなければ、ログインのあとにこの画面へ戻る）
function Join() {
  const { token } = useParams<{ token: string }>();
  const router = useRouter();
  const [invite, setInvite] = useState<InvitePreview | null>(null);
  const [state, setState] = useState<"loading" | "ok" | "missing">("loading");
  const [error, setError] = useState("");
  const [sending, setSending] = useState(false);

  useEffect(() => {
    brigadesApi.openInvite(token).then(
      (i) => {
        setInvite(i);
        setState("ok");
      },
      (e) => {
        // ない ID（URL の打ち間違い、発行した人が抜けたなど）と、形の正しくない ID
        if (e instanceof ApiError && (e.code === "NOT_FOUND" || e.code === "VALIDATION_FAILED")) setState("missing");
        else setError(failure(e).error);
      },
    );
  }, [token]);

  if (state === "loading" && !error) return <Loading />;
  if (state === "missing" || (invite && invite.status !== "active" && !invite.alreadyMember)) {
    return (
      <Card className="space-y-3 text-center">
        <p className="text-4xl" aria-hidden>
          ⌛
        </p>
        <p className="text-sm">この招待リンクは無効か、期限（7 日）が切れています。仲間に新しいリンクをもらってください。</p>
        <LinkButton href="/brigades" variant="secondary">
          旅団一覧へ
        </LinkButton>
      </Card>
    );
  }
  if (!invite) return <ErrorText>{error}</ErrorText>;

  async function join() {
    if (invite!.alreadyMember) return router.replace(`/brigades/${invite!.brigade.id}`);
    setSending(true);
    try {
      const b = await brigadesApi.acceptInvite(token);
      router.replace(`/brigades/${b.id}`);
    } catch (e) {
      setError(failure(e).error);
      setSending(false);
    }
  }

  return (
    <Card className="space-y-3 text-center">
      <p className="text-5xl" aria-hidden>
        🚩
      </p>
      <p className="text-sm text-stone-600">旅団に招待されています</p>
      <h1 className="text-xl font-black">{invite.brigade.name}</h1>
      <p className="text-sm text-stone-600">団員 {invite.brigade.memberCount} 人</p>
      <ErrorText>{error}</ErrorText>
      <Button className="w-full" onClick={join} disabled={sending}>
        {invite.alreadyMember ? "旅団を開く（参加済み）" : "旅団に参加する"}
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
