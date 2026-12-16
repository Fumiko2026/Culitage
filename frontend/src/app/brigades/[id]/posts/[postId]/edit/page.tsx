"use client";

import { useParams, useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { PostForm } from "@/components/PostForm";
import { SiteName } from "@/components/SiteName";
import { Card, Loading, PageHeader } from "@/components/ui";
import { failure } from "@/lib/auth";
import { useBrigade } from "@/lib/brigade-context";
import { postsApi, type Post } from "@/lib/posts";

// 画面 6（編集）：自分のごはん投稿の編集（FR-POST-03）。遺産は変えられない
export default function EditPost() {
  const { postId } = useParams<{ postId: string }>();
  const { brigade, reload } = useBrigade();
  const router = useRouter();
  const [post, setPost] = useState<Post | null>(null);
  const [state, setState] = useState<"loading" | "ok" | "ng">("loading");

  useEffect(() => {
    postsApi.get(postId).then(
      (p) => {
        setPost(p);
        setState(p.canEdit && p.brigadeId === brigade.id ? "ok" : "ng");
      },
      () => setState("ng"),
    );
  }, [postId, brigade.id]);

  const back = `/brigades/${brigade.id}`;
  if (state === "loading") return <Loading />;
  if (state === "ng" || !post) {
    return (
      <>
        <PageHeader title="投稿の編集" back={back} />
        <Card className="m-4 text-sm">この投稿は編集できません（自分の投稿だけ編集できます）。</Card>
      </>
    );
  }

  return (
    <>
      <PageHeader title="投稿の編集" back={back} />
      <main className="space-y-4 p-4">
        <p className="rounded-xl bg-amber-100 px-3 py-2 text-sm">
          📍 <SiteName site={post.site} />
        </p>
        <PostForm
          initial={post}
          submitLabel="保存する"
          onSubmit={async (input) => {
            try {
              await postsApi.update(post.id, input);
              await reload();
              router.push(back);
              return null;
            } catch (e) {
              return failure(e);
            }
          }}
        />
      </main>
    </>
  );
}
