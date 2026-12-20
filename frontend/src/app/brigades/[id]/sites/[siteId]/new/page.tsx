"use client";

import { useParams, useRouter } from "next/navigation";
import { CookHint } from "@/components/CookHint";
import { PostForm } from "@/components/PostForm";
import { SiteName } from "@/components/SiteName";
import { Loading, PageHeader } from "@/components/ui";
import { failure } from "@/lib/auth";
import { useBrigade } from "@/lib/brigade-context";
import { useHeritage } from "@/lib/heritage";
import { postsApi } from "@/lib/posts";

// 画面 6（作成）：ごはん投稿の作成（FR-POST-01、02）
export default function NewPost() {
  const { siteId } = useParams<{ siteId: string }>();
  const { brigade, reload } = useBrigade();
  const { heritage: h } = useHeritage();
  const router = useRouter();
  if (!h) return <Loading />;
  const site = h.siteById.get(Number(siteId));
  if (!site) return <p className="p-6 text-sm">この世界遺産は見つかりませんでした。</p>;

  return (
    <>
      <PageHeader title="料理を投稿" back={`/brigades/${brigade.id}/sites/${site.id}`} />
      <main className="space-y-4 p-4">
        <p className="rounded-xl bg-amber-100 px-3 py-2 text-sm">
          📍 <b><SiteName site={site} /></b>
        </p>
        <CookHint
          compact
          countries={site.countryCodes.map((code) => ({ code, nameJa: h.countryByCode.get(code)?.nameJa ?? code }))}
        />
        <PostForm
          submitLabel="投稿する"
          onSubmit={async (input) => {
            try {
              await postsApi.create(brigade.id, site.id, input);
              await reload(); // スタンプとお題クリアが変わる
              router.push(`/brigades/${brigade.id}`);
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
