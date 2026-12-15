"use client";

import { useParams, useRouter } from "next/navigation";
import { PostForm } from "@/components/PostForm";
import { PageHeader } from "@/components/ui";
import { siteName, useHeritage } from "@/lib/heritage";
import { stampedSiteIds, useStore } from "@/lib/mock-store";
import { useBrigade } from "@/lib/use-brigade";

// 画面 6（作成）：ごはん投稿の作成（FR-POST-01、02）
export default function NewPost() {
  const { siteId } = useParams<{ siteId: string }>();
  const brigade = useBrigade();
  const { state, createPost } = useStore();
  const h = useHeritage();
  const router = useRouter();
  const site = h.siteById.get(Number(siteId));
  if (!site) return <p className="p-6 text-sm">この世界遺産は見つかりませんでした。</p>;

  const firstStamp = !stampedSiteIds(state.posts, brigade.id).has(site.id);

  return (
    <>
      <PageHeader title="料理を投稿" back={`/brigades/${brigade.id}/sites/${site.id}`} />
      <main className="space-y-4 p-4">
        <p className="rounded-xl bg-amber-100 px-3 py-2 text-sm">
          📍 <b>{siteName(site)}</b>
          {firstStamp && <span className="mt-1 block text-xs text-orange-800">投稿すると、旅団に新しいスタンプが押されます 🍽️</span>}
        </p>
        <PostForm
          submitLabel="投稿する"
          onSubmit={(input) => {
            createPost(brigade.id, site.id, input);
            router.push(`/brigades/${brigade.id}`);
          }}
        />
      </main>
    </>
  );
}
