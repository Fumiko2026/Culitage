"use client";

import { useParams } from "next/navigation";
import { useStore } from "./mock-store";
import type { Brigade } from "./types";

/** 旅団の中の画面で、いまの旅団を取る（団員かどうかは layout で確認済み） */
export function useBrigade(): Brigade {
  const { id } = useParams<{ id: string }>();
  const { state } = useStore();
  return state.brigades.find((b) => b.id === id)!;
}
