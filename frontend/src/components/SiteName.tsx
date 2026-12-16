import type { components } from "@/api/schema";

type SiteRef = components["schemas"]["SiteRef"];

/** 世界遺産の名前。日本語名がなければ英語名を出す（FR-SITE-03）。 */
export function siteDisplayName(site: SiteRef): string {
  return site.nameJa ?? site.nameEn;
}

export function SiteName({ site }: { site: SiteRef }) {
  const name = siteDisplayName(site);
  // 英語名で出すときは、読み上げや字形のために言語を英語と伝える
  return <span lang={site.nameJa ? undefined : "en"}>{name}</span>;
}
