"use client";

import Link from "next/link";
import { useParams, usePathname } from "next/navigation";
import { RequireLogin } from "@/components/RequireLogin";
import { Card, LinkButton } from "@/components/ui";
import { useStore } from "@/lib/mock-store";

// 旅団の中の画面の共通部分：団員かどうかの確認（FR-POST-05）と、下のタブ
function BrigadeFrame({ children }: { children: React.ReactNode }) {
  const { id } = useParams<{ id: string }>();
  const pathname = usePathname();
  const { me, state } = useStore();
  const brigade = state.brigades.find((b) => b.id === id);

  if (!brigade || !brigade.memberIds.includes(me!.id)) {
    return (
      <main className="p-6">
        <Card className="space-y-3 text-center">
          <p className="text-4xl">🔒</p>
          <p className="text-sm text-stone-700">この旅団は見られません。団員だけが見られます。</p>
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
    <div className="pb-20">
      {children}
      <nav className="fixed bottom-0 left-1/2 z-[1000] grid w-full max-w-md -translate-x-1/2 grid-cols-3 border-t border-amber-100 bg-white/95 pb-[env(safe-area-inset-bottom)] backdrop-blur">
        {tabs.map((t) => (
          <Link
            key={t.href}
            href={t.href}
            className={`flex flex-col items-center py-2 text-xs font-bold ${t.active ? "text-orange-700" : "text-stone-500"}`}
          >
            <span className="text-lg">{t.icon}</span>
            {t.label}
          </Link>
        ))}
      </nav>
    </div>
  );
}

export default function BrigadeLayout({ children }: { children: React.ReactNode }) {
  return (
    <RequireLogin>
      <BrigadeFrame>{children}</BrigadeFrame>
    </RequireLogin>
  );
}
