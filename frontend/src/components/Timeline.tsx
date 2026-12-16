"use client";

import { useCallback, useEffect, useState } from "react";
import { failure } from "@/lib/auth";
import { postsApi, type Post } from "@/lib/posts";
import { PostCard } from "./PostCard";
import { Card, ErrorText } from "./ui";

// 投稿の一覧（新しい順。20 件ずつ）。旅団ホーム（FR-POST-04）と、遺産の詳細（FR-SITE-04）で使う
export function Timeline({
  brigadeId,
  siteId,
  empty,
  onChanged,
}: {
  brigadeId: string;
  siteId?: number;
  empty: React.ReactNode;
  /** 投稿を消したとき（スタンプやお題クリアが変わるので、ほかの部分も読み直す） */
  onChanged?: () => void;
}) {
  const [posts, setPosts] = useState<Post[] | null>(null);
  const [next, setNext] = useState<string | null>(null);
  const [error, setError] = useState("");

  const load = useCallback(
    async (before?: string) => {
      try {
        const page = await postsApi.list(brigadeId, { siteId, before });
        setPosts((p) => (before && p ? [...p, ...page.items] : page.items));
        setNext(page.nextBefore);
      } catch (e) {
        setError(failure(e).error);
      }
    },
    [brigadeId, siteId],
  );

  useEffect(() => {
    // 投稿を、サーバー（API）から読む
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void load();
  }, [load]);

  if (error) return <ErrorText>{error}</ErrorText>;
  if (!posts) return <p className="text-center text-sm text-stone-500">読み込み中…</p>;
  if (posts.length === 0) return <Card className="text-sm text-stone-600">{empty}</Card>;
  return (
    <div className="space-y-3">
      {posts.map((p) => (
        <PostCard
          key={p.id}
          post={p}
          showSite={siteId === undefined}
          onDeleted={() => {
            setPosts((ps) => ps?.filter((x) => x.id !== p.id) ?? null);
            onChanged?.();
          }}
        />
      ))}
      {next && (
        <button onClick={() => load(next)} className="w-full py-2 text-sm font-bold text-orange-700">
          もっと見る
        </button>
      )}
    </div>
  );
}
