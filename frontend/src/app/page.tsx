"use client";

import { useRouter } from "next/navigation";
import { useEffect } from "react";
import { RequireLogin } from "@/components/RequireLogin";
import { Loading } from "@/components/ui";

// トップページ：ログインしていれば旅団一覧へ（していなければ RequireLogin がログイン画面へ移す）
function ToBrigades() {
  const router = useRouter();
  useEffect(() => router.replace("/brigades"), [router]);
  return <Loading />;
}

export default function HomePage() {
  return (
    <RequireLogin>
      <ToBrigades />
    </RequireLogin>
  );
}
