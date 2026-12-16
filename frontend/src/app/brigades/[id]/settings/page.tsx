"use client";

import { useRouter } from "next/navigation";
import { useCallback, useEffect, useState } from "react";
import { Avatar, Button, Card, ErrorText, inputClass, PageHeader } from "@/components/ui";
import { failure, useAuth } from "@/lib/auth";
import { useBrigade } from "@/lib/brigade-context";
import { brigadesApi, formatDate, inviteUrl, type Invite, type Member } from "@/lib/brigades";

// 画面 7：旅団の設定（旅団名、招待リンク、団員一覧、キック、抜ける・削除。FR-TEAM-02〜05、要件定義書 3 章の権限表）
// 画面のボタンの出し分けは使いやすさのため。権限はサーバーが確かめる
export default function BrigadeSettings() {
  const { brigade, reload } = useBrigade();
  const { me } = useAuth();
  const router = useRouter();
  const isLeader = brigade.myRole === "leader";
  const [name, setName] = useState(brigade.name);
  const [members, setMembers] = useState<Member[]>([]);
  const [invites, setInvites] = useState<Invite[]>([]);
  const [copied, setCopied] = useState("");
  const [error, setError] = useState("");

  const load = useCallback(async () => {
    try {
      const [m, i] = await Promise.all([brigadesApi.members(brigade.id), brigadesApi.invites(brigade.id)]);
      setMembers(m);
      setInvites(i);
    } catch (e) {
      setError(failure(e).error);
    }
  }, [brigade.id]);

  useEffect(() => {
    // 団員と招待リンクを、サーバー（API）から読む
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void load();
  }, [load]);

  /** 操作して、エラーなら出す。成功したら読み直す */
  async function run(action: () => Promise<unknown>, after?: () => Promise<void> | void) {
    setError("");
    try {
      await action();
      await (after ? after() : load());
    } catch (e) {
      setError(failure(e).error);
    }
  }

  async function copy(id: string) {
    await navigator.clipboard.writeText(inviteUrl(location.origin, id));
    setCopied(id);
  }

  return (
    <>
      <PageHeader title="旅団の設定" back={`/brigades/${brigade.id}`} />
      <main className="space-y-4 p-4">
        <ErrorText>{error}</ErrorText>

        <Card className="space-y-2">
          <h2 className="font-bold">旅団名</h2>
          {isLeader ? (
            <form
              className="flex gap-2"
              onSubmit={(e) => {
                e.preventDefault();
                void run(() => brigadesApi.rename(brigade.id, name), reload);
              }}
            >
              <input
                className={inputClass}
                aria-label="旅団名"
                value={name}
                onChange={(e) => setName(e.target.value)}
                maxLength={30}
              />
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
          {invites.map((inv) => (
            <div key={inv.id} className="space-y-2 rounded-xl bg-amber-50 p-3">
              <p className="break-all font-mono text-xs">{inviteUrl(location.origin, inv.id)}</p>
              <p className="text-xs text-stone-500">
                {inv.createdBy.displayName}さんが発行・{formatDate(inv.expiresAt)} まで
              </p>
              <div className="flex gap-2">
                <Button variant="secondary" className="flex-1 py-1.5" onClick={() => copy(inv.id)}>
                  {copied === inv.id ? "コピーしました" : "リンクをコピー"}
                </Button>
                {inv.canRevoke && (
                  <Button
                    variant="danger"
                    className="py-1.5"
                    onClick={() => run(() => brigadesApi.revokeInvite(brigade.id, inv.id))}
                  >
                    無効にする
                  </Button>
                )}
              </div>
            </div>
          ))}
          <Button className="w-full" onClick={() => run(() => brigadesApi.createInvite(brigade.id))}>
            ＋ 招待リンクを発行
          </Button>
        </Card>

        <Card className="space-y-2">
          <h2 className="font-bold">団員（{members.length} 人）</h2>
          <ul className="divide-y divide-amber-100">
            {members.map((m) => {
              const self = m.user.id === me?.id;
              return (
                <li key={m.user.id} className="flex items-center gap-2 py-2">
                  <Avatar user={m.user} size={32} />
                  <span className="flex-1 text-sm font-bold">
                    {m.user.displayName}
                    {self && <span className="font-normal text-stone-500">（あなた）</span>}
                  </span>
                  {m.role === "leader" && (
                    <span className="rounded-full bg-orange-100 px-2 text-xs font-bold text-orange-700">団長</span>
                  )}
                  {isLeader && !self && (
                    <button
                      className="text-xs font-bold text-red-600"
                      onClick={() =>
                        confirm(
                          `${m.user.displayName}さんを旅団から外しますか？${m.user.displayName}さんの投稿も消え、その分のスタンプも消えます。`,
                        ) && run(() => brigadesApi.kick(brigade.id, m.user.id), async () => {
                          await load();
                          await reload();
                        })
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
            onClick={() =>
              confirm("旅団を削除しますか？投稿とスタンプもすべて消え、元に戻せません。団長は旅団を抜けられないので、抜けるときは削除します。") &&
              run(() => brigadesApi.remove(brigade.id), () => router.replace("/brigades"))
            }
          >
            旅団を削除する
          </Button>
        ) : (
          <Button
            variant="danger"
            className="w-full"
            onClick={() =>
              confirm("旅団から抜けますか？あなたの投稿もこの旅団から消え、その分のスタンプも消えます。") &&
              run(() => brigadesApi.leave(brigade.id), () => router.replace("/brigades"))
            }
          >
            旅団から抜ける
          </Button>
        )}
      </main>
    </>
  );
}
