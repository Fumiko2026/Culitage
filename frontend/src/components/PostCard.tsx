"use client";

import Link from "next/link";
import { useState } from "react";
import { formatDate } from "@/lib/brigades";
import { failure } from "@/lib/auth";
import { postsApi, type Post } from "@/lib/posts";
import { SiteName } from "./SiteName";
import { Avatar } from "./ui";

// ごはん投稿の 1 件（タイムラインと、遺産の詳細で使う）
export function PostCard({ post, showSite = true, onDeleted }: { post: Post; showSite?: boolean; onDeleted: () => void }) {
  const [photo, setPhoto] = useState(0);
  const [open, setOpen] = useState(false);
  const [error, setError] = useState("");

  async function remove() {
    const msg = post.canEdit
      ? "この投稿を削除しますか？写真も消え、元に戻せません。"
      : `${post.author.displayName}さんの投稿を、団長として削除しますか？写真も消え、元に戻せません。`;
    if (!confirm(msg)) return;
    try {
      await postsApi.remove(post.id);
      onDeleted();
    } catch (e) {
      setError(failure(e).error);
    }
  }

  return (
    <article className="overflow-hidden rounded-2xl border border-amber-100 bg-white shadow-sm">
      <div className="flex items-center gap-2 px-3 py-2">
        <Avatar user={post.author} size={28} />
        <span className="text-sm font-bold">{post.author.displayName}</span>
        <span className="ml-auto text-xs text-stone-500">{formatDate(post.createdAt)}</span>
      </div>
      <div className="relative bg-stone-100">
        {/* 署名付き URL（期限つき）なので、Next.js の画像の最適化は使わない */}
        {/* eslint-disable-next-line @next/next/no-img-element */}
        <img
          src={post.photos[photo]?.url}
          alt={`${post.dishName}（${photo + 1} 枚目）`}
          className="aspect-[4/3] w-full object-cover"
          loading="lazy"
        />
        {post.photos.length > 1 && (
          <div className="absolute bottom-2 left-0 right-0 flex justify-center gap-1.5">
            {post.photos.map((p, i) => (
              <button
                key={p.id}
                onClick={() => setPhoto(i)}
                aria-label={`${i + 1} 枚目の写真`}
                aria-pressed={i === photo}
                className={`h-2.5 w-2.5 rounded-full ${i === photo ? "bg-white" : "bg-white/50"}`}
              />
            ))}
          </div>
        )}
      </div>
      <div className="space-y-1 px-3 py-2">
        <h3 className="text-base font-bold">{post.dishName}</h3>
        {showSite && (
          <Link
            href={`/brigades/${post.brigadeId}/sites/${post.site.id}`}
            className="block text-sm text-orange-700 underline-offset-2 hover:underline"
          >
            📍 <SiteName site={post.site} />
          </Link>
        )}
        {post.memo && <p className="text-sm whitespace-pre-wrap text-stone-700">{post.memo}</p>}
        {(post.recipe || post.referenceUrl) && (
          <button onClick={() => setOpen(!open)} className="text-xs font-bold text-stone-500" aria-expanded={open}>
            {open ? "▲ 作り方を閉じる" : "▼ 作り方を見る"}
          </button>
        )}
        {open && (
          <div className="rounded-lg bg-amber-50 p-2 text-sm whitespace-pre-wrap">
            {post.recipe}
            {post.referenceUrl && (
              <a
                href={post.referenceUrl}
                target="_blank"
                rel="noopener noreferrer nofollow"
                className="mt-1 block break-all text-orange-700 underline"
              >
                参考にしたレシピ ↗
              </a>
            )}
          </div>
        )}
        {error && <p className="text-xs text-red-700">{error}</p>}
        {(post.canEdit || post.canDelete) && (
          <div className="flex justify-end gap-3 pt-1 text-xs">
            {post.canEdit && (
              <Link href={`/brigades/${post.brigadeId}/posts/${post.id}/edit`} className="font-bold text-stone-600">
                編集
              </Link>
            )}
            {post.canDelete && (
              <button onClick={remove} className="font-bold text-red-600">
                削除
              </button>
            )}
          </div>
        )}
      </div>
    </article>
  );
}
