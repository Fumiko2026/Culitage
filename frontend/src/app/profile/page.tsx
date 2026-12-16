"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { RequireLogin } from "@/components/RequireLogin";
import { Avatar, Button, Card, ErrorText, Field, inputClass, PageHeader } from "@/components/ui";
import { failure, useAuth, type Me } from "@/lib/auth";
import { checkPhoto, resizeImage, uploadPhoto } from "@/lib/photos";

// 画面 8：プロフィール（表示名、アバター画像。FR-AUTH-03）
function Profile({ me }: { me: Me }) {
  const { updateProfile, logout } = useAuth();
  const router = useRouter();
  const [displayName, setDisplayName] = useState(me.displayName);
  const [error, setError] = useState("");
  const [saved, setSaved] = useState(false);
  const [sending, setSending] = useState(false);
  const [avatarBusy, setAvatarBusy] = useState(false);

  async function save(e: React.FormEvent) {
    e.preventDefault();
    setSending(true);
    const r = await updateProfile({ displayName });
    setSending(false);
    if (r.ok) {
      setError("");
      setSaved(true);
    } else {
      setError(r.fieldErrors.displayName ?? r.error);
      setSaved(false);
    }
  }

  /** アバターは、選んだらすぐ変える（256px に小さくしてアップロード） */
  async function pickAvatar(file: File | undefined) {
    if (!file) return;
    const problem = checkPhoto(file);
    if (problem) return setError(problem);
    setError("");
    setAvatarBusy(true);
    try {
      const photo = await uploadPhoto(await resizeImage(file, 256), "avatar");
      const r = await updateProfile({ avatarPhotoId: photo.id });
      if (!r.ok) setError(r.error);
    } catch (e) {
      setError(e instanceof Error && !("code" in e) ? e.message : failure(e).error);
    } finally {
      setAvatarBusy(false);
    }
  }

  async function removeAvatar() {
    setAvatarBusy(true);
    const r = await updateProfile({ avatarPhotoId: null });
    if (!r.ok) setError(r.error);
    setAvatarBusy(false);
  }

  return (
    <>
      <PageHeader title="プロフィール" back="/brigades" />
      <main className="space-y-4 p-4">
        <Card>
          <form className="space-y-4" onSubmit={save}>
            <div className="flex items-center gap-4">
              <Avatar user={{ displayName: displayName || me.displayName, avatarUrl: me.avatarUrl }} size={72} />
              <div className="space-y-1">
                <label className="block cursor-pointer text-sm font-bold text-orange-700">
                  {avatarBusy ? "送っています…" : "画像をえらぶ"}
                  <input
                    type="file"
                    accept="image/jpeg,image/png,image/webp"
                    className="sr-only"
                    disabled={avatarBusy}
                    onChange={(e) => {
                      void pickAvatar(e.target.files?.[0]);
                      e.target.value = "";
                    }}
                  />
                </label>
                {me.avatarUrl && (
                  <button type="button" className="text-xs text-stone-500" onClick={removeAvatar} disabled={avatarBusy}>
                    画像を外す
                  </button>
                )}
              </div>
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
  // 保存するたびに入力欄を作り直さないよう、ユーザーごとに 1 つ
  return me ? <Profile key={me.id} me={me} /> : null;
}

export default function ProfilePage() {
  return (
    <RequireLogin>
      <ProfileForMe />
    </RequireLogin>
  );
}
