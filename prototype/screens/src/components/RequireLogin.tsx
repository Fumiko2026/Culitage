"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { useStore } from "@/lib/mock-store";

/** ログインしていなければログイン画面へ */
export function RequireLogin({ children }: { children: React.ReactNode }) {
  const { me } = useStore();
  const router = useRouter();
  useEffect(() => {
    if (!me) {
      // 招待リンクから来たときだけ、ログインのあとに戻す（ログアウトしたときは戻さない）
      if (location.pathname.startsWith("/join/")) sessionStorage.setItem("culitage-after-login", location.pathname);
      router.replace("/login");
    }
  }, [me, router]);
  return me ? children : null;
}
