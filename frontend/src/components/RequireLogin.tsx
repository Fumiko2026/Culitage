"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { Loading } from "@/components/ui";
import { rememberAfterLogin, useAuth } from "@/lib/auth";

/** ログインしていなければ、ログイン画面へ移す */
export function RequireLogin({ children }: { children: React.ReactNode }) {
  const { status } = useAuth();
  const router = useRouter();
  useEffect(() => {
    if (status === "anonymous") {
      // 招待リンクから来たときだけ、ログインのあとに戻す（ログアウトしたときは戻さない）
      if (location.pathname.startsWith("/join/")) rememberAfterLogin(location.pathname);
      router.replace("/login");
    }
  }, [status, router]);
  return status === "authenticated" ? children : <Loading />;
}
