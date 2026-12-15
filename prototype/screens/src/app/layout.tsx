import type { Metadata, Viewport } from "next";
import { Suspense } from "react";
import { MockStoreProvider } from "@/lib/mock-store";
import "./globals.css";

export const metadata: Metadata = {
  title: "世界遺産ごはん旅団（試作）",
  description: "世界遺産の料理を仲間と作って、旅団の世界地図を埋めよう",
};

export const viewport: Viewport = {
  themeColor: "#fff7ed",
};

function Loading() {
  return (
    <div className="flex min-h-dvh items-center justify-center text-stone-500">
      <span className="animate-pulse">🍲 読み込み中…</span>
    </div>
  );
}

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ja">
      <body className="min-h-dvh">
        <div className="mx-auto min-h-dvh max-w-md bg-[#fffbf5] shadow-sm">
          <Suspense fallback={<Loading />}>
            <MockStoreProvider>{children}</MockStoreProvider>
          </Suspense>
        </div>
      </body>
    </html>
  );
}
