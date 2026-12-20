"use client";

import { useParams } from "next/navigation";
import { useEffect, useState } from "react";
import { CookHint } from "@/components/CookHint";
import { SiteName } from "@/components/SiteName";
import { Timeline } from "@/components/Timeline";
import { WorldMap } from "@/components/WorldMap";
import { Button, Card, ErrorText, LinkButton, Loading, PageHeader } from "@/components/ui";
import { ApiError, api } from "@/lib/api";
import { failure } from "@/lib/auth";
import { useBrigade } from "@/lib/brigade-context";
import { brigadesApi } from "@/lib/brigades";
import { CATEGORY_LABEL, type SiteDetail } from "@/lib/heritage";
import { useStamps } from "@/lib/stamps";

// 画面 5：世界遺産の詳細（遺産の情報、小さな地図、公式・Wikipedia へのリンク、お題にする、旅団の投稿。FR-SITE-02、04、FR-TEAM-06）
export default function SiteDetailPage() {
  const { siteId } = useParams<{ siteId: string }>();
  const { brigade, reload } = useBrigade();
  const { stamps, reload: reloadStamps } = useStamps(brigade.id);
  const [site, setSite] = useState<SiteDetail | null>(null);
  const [state, setState] = useState<"loading" | "ok" | "missing" | "error">("loading");
  const [error, setError] = useState("");
  const [topicError, setTopicError] = useState("");
  const [settingTopic, setSettingTopic] = useState(false);

  useEffect(() => {
    let cancelled = false;
    api.get<SiteDetail>(`/sites/${encodeURIComponent(siteId)}`).then(
      (s) => {
        if (cancelled) return;
        setSite(s);
        setState("ok");
      },
      (e) => {
        if (cancelled) return;
        if (e instanceof ApiError && (e.code === "NOT_FOUND" || e.code === "VALIDATION_FAILED")) setState("missing");
        else {
          setError(failure(e).error);
          setState("error");
        }
      },
    );
    return () => {
      cancelled = true;
    };
  }, [siteId]);

  const back = `/brigades/${brigade.id}/sites`;
  if (state === "loading") return <Loading />;
  if (!site) {
    return (
      <>
        <PageHeader title="世界遺産" back={back} />
        <main className="p-4">
          {state === "error" ? <ErrorText>{error}</ErrorText> : <p className="text-sm">この世界遺産は見つかりませんでした。</p>}
        </main>
      </>
    );
  }

  const isTopic = brigade.topic?.site.id === site.id;
  const stamped = stamps?.stamps.some((s) => s.siteId === site.id) ?? false;
  const name = site.nameJa ?? site.nameEn;
  const wikipedia = site.wikipediaJaUrl ?? site.wikipediaEnUrl;
  return (
    <>
      <PageHeader title={<SiteName site={site} />} back={back} />
      <main className="space-y-4 p-4">
        <Card className="space-y-2">
          <div className="flex flex-wrap items-center gap-2">
            {site.category && (
              <span className="rounded-full bg-amber-100 px-2 py-0.5 text-xs font-bold text-amber-800">
                {CATEGORY_LABEL[site.category]}
              </span>
            )}
            {stamped && (
              <span className="rounded-full bg-orange-600 px-2 py-0.5 text-xs font-bold text-white">🍽️ スタンプ済み</span>
            )}
            {isTopic && (
              <span className="rounded-full bg-orange-100 px-2 py-0.5 text-xs font-bold text-orange-700">いまのお題</span>
            )}
          </div>
          <h2 className="text-xl font-black leading-snug">
            <SiteName site={site} />
          </h2>
          {site.nameJa && (
            <p className="text-sm text-stone-500" lang="en">
              {site.nameEn}
            </p>
          )}
          <dl className="grid grid-cols-[4.5rem_1fr] gap-y-1 text-sm">
            <dt className="text-stone-500">国</dt>
            <dd>{site.countries.map((c) => c.nameJa).join("・")}</dd>
            <dt className="text-stone-500">登録年</dt>
            <dd>{site.inscribedYear ? `${site.inscribedYear} 年` : "—"}</dd>
          </dl>
          <div className="flex flex-wrap gap-x-4 gap-y-1 pt-1 text-sm font-bold text-orange-700">
            <a href={site.unescoUrl} target="_blank" rel="noopener noreferrer" className="underline">
              ユネスコ公式ページ ↗
            </a>
            {wikipedia && (
              <a href={wikipedia} target="_blank" rel="noopener noreferrer" className="underline">
                Wikipedia ↗
              </a>
            )}
          </div>
        </Card>

        <CookHint countries={site.countries} />

        {site.latitude != null && site.longitude != null ? (
          <WorldMap
            label={`${name}の場所の地図`}
            sites={[{ id: site.id, name, latitude: site.latitude, longitude: site.longitude }]}
            colorCountries={site.countryCodes}
            center={[site.latitude, site.longitude]}
            zoom={4}
            className="h-48"
          />
        ) : (
          <p className="text-xs text-stone-500">この遺産は位置のデータがないため、地図にピンを立てられません。</p>
        )}

        <div className="flex gap-2">
          <LinkButton href={`/brigades/${brigade.id}/sites/${site.id}/new`} className="flex-1">
            📷 この遺産の料理を投稿
          </LinkButton>
          {!isTopic && (
            <Button
              variant="secondary"
              disabled={settingTopic}
              onClick={async () => {
                setSettingTopic(true);
                setTopicError("");
                try {
                  await brigadesApi.setTopic(brigade.id, site.id);
                  await reload(); // お題のしるしと、旅団ホームのお題が変わる
                } catch (e) {
                  setTopicError(failure(e).error);
                }
                setSettingTopic(false);
              }}
            >
              お題にする
            </Button>
          )}
        </div>
        <ErrorText>{topicError}</ErrorText>

        <section className="space-y-3">
          <h3 className="font-bold">🍽️ 旅団の投稿</h3>
          <Timeline
            brigadeId={brigade.id}
            siteId={site.id}
            onChanged={() => {
              void reload();
              void reloadStamps();
            }}
            empty="まだ投稿がありません。この遺産がある国の料理を作って、スタンプを押しましょう！"
          />
        </section>

        <p className="text-center text-[10px] text-stone-400">遺産のデータ：Wikidata（CC0）</p>
      </main>
    </>
  );
}
