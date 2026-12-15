"use client";

import dynamic from "next/dynamic";
import type { WorldMapProps } from "./WorldMapInner";

const WorldMapInner = dynamic(() => import("./WorldMapInner"), {
  ssr: false,
  loading: () => <div className="h-72 w-full animate-pulse rounded-2xl bg-amber-100" />,
});

export default function WorldMap(props: WorldMapProps) {
  return <WorldMapInner {...props} />;
}
