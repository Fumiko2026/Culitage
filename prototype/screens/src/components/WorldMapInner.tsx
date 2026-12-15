"use client";

// Leaflet は import しただけで window を読むので、next/dynamic（ssr: false）で読み込む（WorldMap.tsx）。

import "leaflet/dist/leaflet.css";
import L from "leaflet";
import { useEffect, useRef } from "react";
import { countryCode, siteName, useBorders } from "@/lib/heritage";
import type { Site } from "@/lib/types";

export type WorldMapProps = {
  sites: Site[]; // ピンを立てる遺産
  colorCountries: Set<string>; // 色を付ける国（ISO 3 文字）
  center?: [number, number];
  zoom?: number;
  onSiteClick?: (site: Site) => void;
  fitToSites?: boolean;
  className?: string;
};

const stampIcon = L.divIcon({
  className: "",
  html: '<div class="stamp-pin">🍽️</div>',
  iconSize: [30, 30],
  iconAnchor: [15, 15],
});

export default function WorldMapInner({
  sites,
  colorCountries,
  center = [25, 20],
  zoom = 1,
  onSiteClick,
  fitToSites = false,
  className = "h-72",
}: WorldMapProps) {
  const borders = useBorders();
  const el = useRef<HTMLDivElement>(null);
  const clickRef = useRef(onSiteClick);
  useEffect(() => {
    clickRef.current = onSiteClick;
  });

  useEffect(() => {
    if (!el.current) return;
    // Canvas の描画（preferCanvas）は、動いている途中で画面を離れるとエラーになったので、標準の SVG にする
    const map = L.map(el.current, { worldCopyJump: true, zoomSnap: 0.5 }).setView(center, zoom);
    // OpenStreetMap のタイル。利用ルール（docs/prototype-results.md 3 章）：出典を見えるように表示する
    L.tileLayer("https://tile.openstreetmap.org/{z}/{x}/{y}.png", {
      maxZoom: 18,
      attribution: '&copy; <a href="https://www.openstreetmap.org/copyright">OpenStreetMap</a> contributors',
    }).addTo(map);
    L.geoJSON(borders, {
      interactive: false,
      style: (f) =>
        f && colorCountries.has(countryCode(f as Parameters<typeof countryCode>[0]))
          ? { color: "#c2410c", weight: 1, fillColor: "#fb923c", fillOpacity: 0.45 }
          : { color: "#a8a29e", weight: 0.4, fillOpacity: 0 },
    }).addTo(map);
    const points: L.LatLngTuple[] = [];
    for (const s of sites) {
      if (s.lat == null || s.lon == null) continue;
      points.push([s.lat, s.lon]);
      L.marker([s.lat, s.lon], { icon: stampIcon, title: siteName(s) })
        .on("click", () => clickRef.current?.(s))
        .addTo(map);
    }
    // スタンプが 2 つ以上あれば、全部が見えるように合わせる
    if (fitToSites && points.length > 1) map.fitBounds(points, { padding: [24, 24], maxZoom: 4, animate: false });
    // cacheComponents の Activity で、隠れた画面の effect は片付けられ、戻ると作り直される
    return () => {
      map.stop();
      map.remove();
    };
    // 中心とズームは最初の表示だけに使う
    // eslint-disable-next-line react-hooks/exhaustive-deps
  }, [borders, sites, colorCountries, fitToSites]);

  return <div ref={el} className={`w-full overflow-hidden rounded-2xl ${className}`} />;
}
