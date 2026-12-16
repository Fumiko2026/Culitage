"use client";

import { useCallback, useEffect, useState } from "react";
import type { components } from "@/api/schema";
import { api } from "@/lib/api";

// スタンプと地図の色（GET /api/brigades/{id}/stamps。FR-MAP-01、02、04、05）
export type StampMap = components["schemas"]["StampMap"];

export function useStamps(brigadeId: string): { stamps: StampMap | null; error: unknown; reload: () => Promise<void> } {
  const [stamps, setStamps] = useState<StampMap | null>(null);
  const [error, setError] = useState<unknown>(null);
  const reload = useCallback(async () => {
    try {
      setStamps(await api.get<StampMap>(`/brigades/${brigadeId}/stamps`));
    } catch (e) {
      setError(e);
    }
  }, [brigadeId]);
  useEffect(() => {
    // スタンプを、サーバー（API）から読む
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void reload();
  }, [reload]);
  return { stamps, error, reload };
}
