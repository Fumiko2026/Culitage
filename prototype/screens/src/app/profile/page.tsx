"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { RequireLogin } from "@/components/RequireLogin";
import { Avatar, Button, Card, ErrorText, Field, inputClass, PageHeader } from "@/components/ui";
import { checkPhoto, resizeImage } from "@/lib/image";
import { useStore } from "@/lib/mock-store";

// 画面 8：プロフィール（表示名、アバター画像。FR-AUTH-03）
function Profile() {
  const { me, updateProfile, logout, resetData } = useStore();
  const router = useRouter();
  const [displayName, setDisplayName] = useState(me!.displayName);
  const [avatar, setAvatar] = useState(me!.avatar);
  const [error, setError] = useState("");
  const [saved, setSaved] = useState(false);

  async function pick(file: File | undefined) {
    if (!file) return;
    const problem = checkPhoto(file);
    if (problem) return setError(problem);
    setError("");
    setAvatar(await resizeImage(file, 256));
  }

  return (
    <>
      <PageHeader title="プロフィール" back="/brigades" />
      <main className="space-y-4 p-4">
        <Card>
          <form
            className="space-y-4"
            onSubmit={(e) => {
              e.preventDefault();
              if (!displayName.trim()) return setError("表示名を入れてください");
              updateProfile(displayName.trim(), avatar);
              setSaved(true);
            }}
          >
            <div className="flex items-center gap-4">
              <Avatar user={{ ...me!, displayName, avatar }} size={72} />
              <div className="space-y-1">
                <label className="block cursor-pointer text-sm font-bold text-orange-700">
                  画像を選ぶ
                  <input type="file" accept="image/jpeg,image/png,image/webp" className="sr-only" onChange={(e) => pick(e.target.files?.[0])} />
                </label>
                {avatar && (
                  <button type="button" className="text-xs text-stone-500" onClick={() => setAvatar(null)}>
                    画像を外す
                  </button>
                )}
              </div>
            </div>
            <Field label="表示名">
              <input className={inputClass} value={displayName} onChange={(e) => setDisplayName(e.target.value)} maxLength={20} />
            </Field>
            <p className="text-xs text-stone-500">ユーザー ID：{me!.id}</p>
            <ErrorText>{error}</ErrorText>
            <Button type="submit" className="w-full">
              {saved ? "保存しました ✓" : "保存する"}
            </Button>
          </form>
        </Card>
        <Button
          variant="secondary"
          className="w-full"
          onClick={() => {
            logout();
            router.replace("/login");
          }}
        >
          ログアウト
        </Button>
        <button
          className="w-full text-xs text-stone-400"
          onClick={() => confirm("試作のデータを最初の状態に戻しますか？") && resetData()}
        >
          （試作のみ）データを最初の状態に戻す
        </button>
      </main>
    </>
  );
}

export default function ProfilePage() {
  return (
    <RequireLogin>
      <Profile />
    </RequireLogin>
  );
}
