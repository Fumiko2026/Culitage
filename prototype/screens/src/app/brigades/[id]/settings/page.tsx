"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { Avatar, Button, Card, formatDate, inputClass, PageHeader } from "@/components/ui";
import { useStore } from "@/lib/mock-store";
import { useBrigade } from "@/lib/use-brigade";

// 画面 7：旅団の設定（旅団名、招待リンク、団員一覧、キック、退出・削除。FR-TEAM-02〜05、3 章の権限表）
export default function BrigadeSettings() {
  const brigade = useBrigade();
  const { me, userById, renameBrigade, createInvite, revokeInvite, kick, leave, deleteBrigade } = useStore();
  const router = useRouter();
  const isLeader = me!.id === brigade.leaderId;
  const [name, setName] = useState(brigade.name);
  const [copied, setCopied] = useState("");

  const activeInvites = brigade.invites.filter((i) => !i.revoked && new Date(i.expiresAt) > new Date());
  const inviteUrl = (token: string) => `${location.origin}/join/${token}`;

  async function copy(token: string) {
    await navigator.clipboard.writeText(inviteUrl(token));
    setCopied(token);
  }

  return (
    <>
      <PageHeader title="旅団の設定" back={`/brigades/${brigade.id}`} />
      <main className="space-y-4 p-4">
        <Card className="space-y-2">
          <h2 className="font-bold">旅団名</h2>
          {isLeader ? (
            <form
              className="flex gap-2"
              onSubmit={(e) => {
                e.preventDefault();
                if (name.trim()) renameBrigade(brigade.id, name);
              }}
            >
              <input className={inputClass} value={name} onChange={(e) => setName(e.target.value)} maxLength={30} />
              <Button type="submit" variant="secondary" disabled={!name.trim() || name.trim() === brigade.name}>
                変更
              </Button>
            </form>
          ) : (
            <p>{brigade.name}</p>
          )}
        </Card>

        <Card className="space-y-3">
          <h2 className="font-bold">仲間を招待する</h2>
          <p className="text-xs text-stone-600">招待リンクは発行から 7 日間使えます。何人でも参加できます。</p>
          {activeInvites.map((inv) => (
            <div key={inv.token} className="space-y-2 rounded-xl bg-amber-50 p-3">
              <p className="break-all font-mono text-xs">{inviteUrl(inv.token)}</p>
              <p className="text-xs text-stone-500">
                {userById(inv.createdBy)?.displayName}さんが発行・{formatDate(inv.expiresAt)} まで
              </p>
              <div className="flex gap-2">
                <Button variant="secondary" className="flex-1 py-1.5" onClick={() => copy(inv.token)}>
                  {copied === inv.token ? "コピーしました" : "リンクをコピー"}
                </Button>
                {(isLeader || inv.createdBy === me!.id) && (
                  <Button variant="danger" className="py-1.5" onClick={() => revokeInvite(brigade.id, inv.token)}>
                    無効にする
                  </Button>
                )}
              </div>
            </div>
          ))}
          <Button className="w-full" onClick={() => createInvite(brigade.id)}>
            ＋ 招待リンクを発行
          </Button>
        </Card>

        <Card className="space-y-2">
          <h2 className="font-bold">団員（{brigade.memberIds.length} 人）</h2>
          <ul className="divide-y divide-amber-100">
            {brigade.memberIds.map((id) => {
              const u = userById(id);
              return (
                <li key={id} className="flex items-center gap-2 py-2">
                  <Avatar user={u} size={32} />
                  <span className="flex-1 text-sm font-bold">
                    {u?.displayName ?? id}
                    {id === me!.id && <span className="font-normal text-stone-500">（あなた）</span>}
                  </span>
                  {id === brigade.leaderId && <span className="rounded-full bg-orange-100 px-2 text-xs font-bold text-orange-700">団長</span>}
                  {isLeader && id !== me!.id && (
                    <button
                      className="text-xs font-bold text-red-600"
                      onClick={() =>
                        confirm(`${u?.displayName}さんを旅団から外しますか？${u?.displayName}さんの投稿も消え、その分のスタンプも消えます。`) &&
                        kick(brigade.id, id)
                      }
                    >
                      外す
                    </button>
                  )}
                </li>
              );
            })}
          </ul>
        </Card>

        {isLeader ? (
          <Button
            variant="danger"
            className="w-full"
            onClick={() => {
              if (confirm("旅団を削除しますか？投稿とスタンプもすべて消えます。団長は旅団を抜けられないので、抜けるときは削除します。")) {
                deleteBrigade(brigade.id);
                router.replace("/brigades");
              }
            }}
          >
            旅団を削除する
          </Button>
        ) : (
          <Button
            variant="danger"
            className="w-full"
            onClick={() => {
              if (confirm("旅団から抜けますか？あなたの投稿もこの旅団から消え、その分のスタンプも消えます。")) {
                leave(brigade.id);
                router.replace("/brigades");
              }
            }}
          >
            旅団から抜ける
          </Button>
        )}
      </main>
    </>
  );
}
