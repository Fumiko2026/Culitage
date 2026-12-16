"use client";

import { createContext, useContext } from "react";
import type { Brigade } from "@/lib/brigades";

// 旅団の中の画面（/brigades/[id]/...）で、いまの旅団を使う。読み込みと団員かの確認は layout が行う
type BrigadeContextValue = {
  brigade: Brigade;
  /** 旅団の情報を読み直す（名前を変えたときなど） */
  reload: () => Promise<void>;
};

export const BrigadeContext = createContext<BrigadeContextValue | null>(null);

export function useBrigade(): BrigadeContextValue {
  const ctx = useContext(BrigadeContext);
  if (!ctx) throw new Error("useBrigade は旅団の画面（/brigades/[id]）の中で使ってください");
  return ctx;
}
