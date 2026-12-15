"use client";

import Link from "next/link";
import { useState } from "react";
import { siteName, useHeritage } from "@/lib/heritage";
import { useStore } from "@/lib/mock-store";
import type { Brigade, Post } from "@/lib/types";
import { Avatar, formatDate } from "./ui";

export function PostCard({ post, brigade, showSite = true }: { post: Post; brigade: Brigade; showSite?: boolean }) {
  const { me, userById, deletePost } = useStore();
  const h = useHeritage();
  const [photo, setPhoto] = useState(0);
  const [open, setOpen] = useState(false);
  const author = userById(post.authorId);
  const site = h.siteById.get(post.siteId);
  const mine = me?.id === post.authorId;
  const isLeader = me?.id === brigade.leaderId;

  function remove() {
    const msg = mine ? "この投稿を削除しますか？" : `${author?.displayName ?? "団員"}さんの投稿を、団長として削除しますか？`;
    if (confirm(msg)) deletePost(post.id);
  }

  return (
    <article className="overflow-hidden rounded-2xl border border-amber-100 bg-white shadow-sm">
      <div className="flex items-center gap-2 px-3 py-2">
        <Avatar user={author} size={28} />
        <span className="text-sm font-bold">{author?.displayName ?? "退出した団員"}</span>
        <span className="ml-auto text-xs text-stone-500">{formatDate(post.createdAt)}</span>
      </div>
      <div className="relative bg-stone-100">
        {/* eslint-disable-next-line @next/next/no-img-element */}
        <img src={post.photos[photo]} alt={post.dishName} className="aspect-[4/3] w-full object-cover" />
        {post.photos.length > 1 && (
          <div className="absolute bottom-2 left-0 right-0 flex justify-center gap-1.5">
            {post.photos.map((_, i) => (
              <button
                key={i}
                onClick={() => setPhoto(i)}
                aria-label={`${i + 1} 枚目の写真`}
                className={`h-2.5 w-2.5 rounded-full ${i === photo ? "bg-white" : "bg-white/50"}`}
              />
            ))}
          </div>
        )}
      </div>
      <div className="space-y-1 px-3 py-2">
        <h3 className="text-base font-bold">{post.dishName}</h3>
        {showSite && site && (
          <Link href={`/brigades/${brigade.id}/sites/${site.id}`} className="block text-sm text-orange-700 underline-offset-2 hover:underline">
            📍 {siteName(site)}
          </Link>
        )}
        {post.memo && <p className="text-sm text-stone-700">{post.memo}</p>}
        {(post.recipe || post.refUrl) && (
          <button onClick={() => setOpen(!open)} className="text-xs font-bold text-stone-500">
            {open ? "▲ 作り方を閉じる" : "▼ 作り方を見る"}
          </button>
        )}
        {open && (
          <div className="rounded-lg bg-amber-50 p-2 text-sm whitespace-pre-wrap">
            {post.recipe}
            {post.refUrl && (
              <a href={post.refUrl} target="_blank" rel="noopener noreferrer" className="mt-1 block break-all text-orange-700 underline">
                参考にしたレシピ
              </a>
            )}
          </div>
        )}
        {(mine || isLeader) && (
          <div className="flex justify-end gap-3 pt-1 text-xs">
            {mine && (
              <Link href={`/brigades/${brigade.id}/posts/${post.id}/edit`} className="font-bold text-stone-600">
                編集
              </Link>
            )}
            <button onClick={remove} className="font-bold text-red-600">
              削除
            </button>
          </div>
        )}
      </div>
    </article>
  );
}
