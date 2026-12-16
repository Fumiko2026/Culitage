"use client";

import Link from "next/link";
import { useParams, usePathname } from "next/navigation";
import { useCallback, useEffect, useMemo, useState } from "react";
import { RequireLogin } from "@/components/RequireLogin";
import { Card, ErrorText, LinkButton, Loading } from "@/components/ui";
import { ApiError } from "@/lib/api";
import { failure } from "@/lib/auth";
import { BrigadeContext } from "@/lib/brigade-context";
import { brigadesApi, type Brigade } from "@/lib/brigades";

// 旅団の中の画面の共通部分：旅団の読み込み（団員でなければ 404 が返る。FR-POST-05）と、下のタブ
function BrigadeFrame({ children }: { children: React.ReactNode }) {
  const { id } = useParams<{ id: string }>();
  const pathname = usePathname();
  const [brigade, setBrigade] = useState<Brigade | null>(null);
  const [state, setState] = useState<"loading" | "ok" | "hidden" | "error">("loading");
  const [error, setError] = useState("");

  const reload = useCallback(async () => {
    try {
      setBrigade(await brigadesApi.get(id));
      setState("ok");
    } catch (e) {
      if (e instanceof ApiError && e.code === "NOT_FOUND") {
        setState("hidden");
      } else {
        setError(failure(e).error);
        setState("error");
      }
    }
  }, [id]);

  useEffect(() => {
    // 旅団の情報を、サーバー（API）から読む
    // eslint-disable-next-line react-hooks/set-state-in-effect
    void reload();
  }, [reload]);

  const value = useMemo(() => (brigade ? { brigade, reload } : null), [brigade, reload]);

  if (state === "loading") return <Loading />;
  if (state === "hidden" || state === "error" || !value) {
    return (
      <main className="p-6">
        <Card className="space-y-3 text-center">
          <p className="text-4xl" aria-hidden>
            🔒
          </p>
          {state === "error" ? (
            <ErrorText>{error}</ErrorText>
          ) : (
            <p className="text-sm text-stone-700">この旅団は見つからないか、団員だけが見られます。</p>
          )}
          <LinkButton href="/brigades" variant="secondary">
            旅団一覧へ
          </LinkButton>
        </Card>
      </main>
    );
  }

  const base = `/brigades/${id}`;
  const tabs = [
    { href: base, label: "ホーム", icon: "🏠", active: pathname === base },
    { href: `${base}/sites`, label: "遺産を探す", icon: "🔍", active: pathname.startsWith(`${base}/sites`) },
    { href: `${base}/settings`, label: "旅団の設定", icon: "⚙️", active: pathname.startsWith(`${base}/settings`) },
  ];

  return (
    <BrigadeContext.Provider value={value}>
      <div className="pb-20">
        {children}
        <nav className="fixed bottom-0 left-1/2 z-[1000] grid w-full max-w-md -translate-x-1/2 grid-cols-3 border-t border-amber-100 bg-white/95 pb-[env(safe-area-inset-bottom)] backdrop-blur">
          {tabs.map((t) => (
            <Link
              key={t.href}
              href={t.href}
              aria-current={t.active ? "page" : undefined}
              className={`flex flex-col items-center py-2 text-xs font-bold ${t.active ? "text-orange-700" : "text-stone-500"}`}
            >
              <span className="text-lg" aria-hidden>
                {t.icon}
              </span>
              {t.label}
            </Link>
          ))}
        </nav>
      </div>
    </BrigadeContext.Provider>
  );
}

export default function BrigadeLayout({ children }: { children: React.ReactNode }) {
  return (
    <RequireLogin>
      <BrigadeFrame>{children}</BrigadeFrame>
    </RequireLogin>
  );
}
