"use client";

import dynamic from "next/dynamic";
import type { WorldMapProps } from "./WorldMapInner";

// Leaflet は読み込んだだけで window を使うので、ブラウザだけで読み込む（サーバーでは描かない）
const WorldMapInner = dynamic(() => import("./WorldMapInner"), {
  ssr: false,
  loading: () => <div className="h-72 w-full animate-pulse rounded-2xl bg-amber-100" />,
});

export function WorldMap(props: WorldMapProps) {
  return <WorldMapInner {...props} />;
}
