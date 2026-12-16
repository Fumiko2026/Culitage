"use client";

import "leaflet/dist/leaflet.css";
import L from "leaflet";
import { useEffect, useRef, useState } from "react";
import { countryCode, loadBorders, type Borders } from "@/lib/borders";

export type MapSite = { id: number; name: string; latitude: number | null; longitude: number | null };

export type WorldMapProps = {
  /** ピンを立てる遺産（緯度経度がない遺産は立てない） */
  sites: MapSite[];
  /** 色を付ける国（ISO の 3 文字） */
  colorCountries: string[];
  center?: [number, number];
  zoom?: number;
  /** ピンを押したとき（FR-MAP-03） */
  onSiteClick?: (siteId: number) => void;
  /** ピンが 2 つ以上あれば、全部が見えるように合わせる */
  fitToSites?: boolean;
  className?: string;
  /** 地図の説明（読み上げ用） */
  label: string;
};

const stampIcon = L.divIcon({
  className: "",
  html: '<div class="stamp-pin" aria-hidden="true">🍽️</div>',
  iconSize: [30, 30],
  iconAnchor: [15, 15],
});

// 世界地図（Leaflet ＋ OpenStreetMap のタイル ＋ Natural Earth の国境）。Phase 3・4 の試作をもとにした
export default function WorldMapInner({
  sites,
  colorCountries,
  center = [25, 20],
  zoom = 1,
  onSiteClick,
  fitToSites = false,
  className = "h-72",
  label,
}: WorldMapProps) {
  const el = useRef<HTMLDivElement>(null);
  const clickRef = useRef(onSiteClick);
  const [borders, setBorders] = useState<Borders | null>(null);
  useEffect(() => {
    clickRef.current = onSiteClick;
  });
  useEffect(() => {
    loadBorders().then(setBorders, () => setBorders(null));
  }, []);

  // 地図を作り直すのは、中身（遺産の番号と国）が変わったときだけ
  const siteKey = sites.map((s) => s.id).join(",");
  const countryKey = colorCountries.join(",");

  useEffect(() => {
    if (!el.current) return;
    // Canvas の描画は、動いている途中で画面を離れるとエラーになった（Phase 4）ので、標準の SVG にする
    const map = L.map(el.current, { worldCopyJump: true, zoomSnap: 0.5 }).setView(center, zoom);
    // OpenStreetMap のタイル。利用ルール（docs/prototype-results.md の 3 章）：出典を見えるように表示する
    L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
      maxZoom: 18,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(map);
    if (borders) {
      const colored = new Set(colorCountries);
      L.geoJSON(borders, {
        interactive: false,
        style: (f) =>
          f && colored.has(countryCode(f.properties))
            ? { color: "#c2410c", weight: 1, fillColor: "#fb923c", fillOpacity: 0.45 }
            : { color: "#a8a29e", weight: 0.4, fillOpacity: 0 },
      }).addTo(map);
    }
    const points: L.LatLngTuple[] = [];
    for (const s of sites) {
      if (s.latitude == null || s.longitude == null) continue;
      points.push([s.latitude, s.longitude]);
      const marker = L.marker([s.latitude, s.longitude], { icon: stampIcon, title: s.name, keyboard: true })
        .on("click", () => clickRef.current?.(s.id))
        .addTo(map);
      // ピン（ボタン）の読み上げの名前を、遺産の名前にする（絵文字の 🍽️ ではなく）
      marker.getElement()?.setAttribute("aria-label", s.name);
    }
    if (fitToSites && points.length > 1) map.fitBounds(points, { padding: [24, 24], maxZoom: 4, animate: false });
    // 画面を離れるときは、地図を片付ける（cacheComponents では、隠れた画面の effect も片付けられ、戻ると作り直される）
    return () => {
      map.stop();
      map.remove();
    };
    // 中心とズームは最初の表示だけに使う。sites と colorCountries は、中身（siteKey、countryKey）で比べる
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [borders, siteKey, countryKey, fitToSites]);

  return <div ref={el} role="region" aria-label={label} className={`w-full overflow-hidden rounded-2xl ${className}`} />;
}
