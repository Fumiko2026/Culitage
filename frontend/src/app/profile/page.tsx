"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { RequireLogin } from "@/components/RequireLogin";
import { Avatar, Button, Card, ErrorText, Field, inputClass, PageHeader } from "@/components/ui";
import { useAuth, type Me } from "@/lib/auth";

// 画面 8：プロフィール（表示名。FR-AUTH-03）。アバター画像は、写真のアップロード（Phase 7 の手順 4）で足す
function Profile({ me }: { me: Me }) {
  const { updateDisplayName, logout } = useAuth();
  const router = useRouter();
  const [displayName, setDisplayName] = useState(me.displayName);
  const [error, setError] = useState("");
  const [saved, setSaved] = useState(false);
  const [sending, setSending] = useState(false);

  async function save(e: React.FormEvent) {
    e.preventDefault();
    setSending(true);
    const r = await updateDisplayName(displayName);
    setSending(false);
    if (r.ok) {
      setError("");
      setSaved(true);
    } else {
      setError(r.fieldErrors.displayName ?? r.error);
      setSaved(false);
    }
  }

  return (
    <>
      <PageHeader title="プロフィール" back="/brigades" />
      <main className="space-y-4 p-4">
        <Card>
          <form className="space-y-4" onSubmit={save}>
            <div className="flex items-center gap-4">
              <Avatar user={{ displayName: displayName || me.displayName, avatarUrl: me.avatarUrl }} size={72} />
              <p className="text-xs text-stone-500">アバター画像は、もうすぐ設定できるようになります</p>
            </div>
            <Field label="表示名">
              <input
                className={inputClass}
                value={displayName}
                onChange={(e) => {
                  setDisplayName(e.target.value);
                  setSaved(false);
                }}
                maxLength={20}
                required
              />
            </Field>
            <p className="text-xs text-stone-500">ユーザー ID：{me.loginId}</p>
            <ErrorText>{error}</ErrorText>
            <Button type="submit" className="w-full" disabled={sending}>
              {saved ? "保存しました ✓" : "保存する"}
            </Button>
          </form>
        </Card>
        <Button
          variant="secondary"
          className="w-full"
          onClick={async () => {
            await logout();
            router.replace("/login");
          }}
        >
          ログアウト
        </Button>
      </main>
    </>
  );
}

function ProfileForMe() {
  const { me } = useAuth();
  // 表示名を保存するたびに作り直さないよう、ユーザーごとに 1 つ
  return me ? <Profile key={me.id} me={me} /> : null;
}

export default function ProfilePage() {
  return (
    <RequireLogin>
      <ProfileForMe />
    </RequireLogin>
  );
}
