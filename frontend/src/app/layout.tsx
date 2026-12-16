import type { Metadata, Viewport } from "next";
import { AuthProvider } from "@/lib/auth";
import "./globals.css";

export const metadata: Metadata = {
  title: "世界遺産ごはん旅団",
  description: "世界遺産の料理を仲間と作って、旅団の世界地図を埋めよう",
};

export const viewport: Viewport = {
  themeColor: "#fff7ed",
};

export default function RootLayout({ children }: LayoutProps<"/">) {
  return (
    <html lang="ja">
      <body className="min-h-dvh">
        {/* スマホの幅で使う前提（NFR-01）。広い画面では中央に寄せる */}
        <div className="mx-auto min-h-dvh max-w-md bg-[#fffbf5] shadow-sm">
          <AuthProvider>{children}</AuthProvider>
        </div>
      </body>
    </html>
  );
}
