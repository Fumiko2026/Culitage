"use client";

import { useParams, useRouter } from "next/navigation";
import { PostForm } from "@/components/PostForm";
import { Card, PageHeader } from "@/components/ui";
import { siteName, useHeritage } from "@/lib/heritage";
import { useStore } from "@/lib/mock-store";
import { useBrigade } from "@/lib/use-brigade";

// 画面 6（編集）：自分のごはん投稿の編集（FR-POST-03）
export default function EditPost() {
  const { postId } = useParams<{ postId: string }>();
  const brigade = useBrigade();
  const { me, state, updatePost } = useStore();
  const h = useHeritage();
  const router = useRouter();
  const post = state.posts.find((p) => p.id === postId && p.brigadeId === brigade.id);

  if (!post || post.authorId !== me!.id) {
    return (
      <>
        <PageHeader title="投稿の編集" back={`/brigades/${brigade.id}`} />
        <Card className="m-4 text-sm">この投稿は編集できません（自分の投稿だけ編集できます）。</Card>
      </>
    );
  }
  const site = h.siteById.get(post.siteId);

  return (
    <>
      <PageHeader title="投稿の編集" back={`/brigades/${brigade.id}`} />
      <main className="space-y-4 p-4">
        {site && <p className="rounded-xl bg-amber-100 px-3 py-2 text-sm">📍 {siteName(site)}</p>}
        <PostForm
          initial={post}
          submitLabel="保存する"
          onSubmit={(input) => {
            updatePost(post.id, input);
            router.push(`/brigades/${brigade.id}`);
          }}
        />
      </main>
    </>
  );
}
