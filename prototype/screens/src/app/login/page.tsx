"use client";

import { useRouter } from "next/navigation";
import { useState } from "react";
import { Button, ErrorText, Field, inputClass } from "@/components/ui";
import { useStore } from "@/lib/mock-store";

// 画面 1：ログイン／新規登録（FR-AUTH-01、02）
export default function LoginPage() {
  const { login, register } = useStore();
  const router = useRouter();
  const [mode, setMode] = useState<"login" | "register">("login");
  const [id, setId] = useState("");
  const [password, setPassword] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [error, setError] = useState("");

  function submit(e: React.FormEvent) {
    e.preventDefault();
    const r = mode === "login" ? login(id.trim(), password) : register(id.trim(), password, displayName);
    if (!r.ok) return setError(r.error);
    const next = sessionStorage.getItem("culitage-after-login");
    sessionStorage.removeItem("culitage-after-login");
    router.replace(next && next !== "/login" ? next : "/brigades");
  }

  return (
    <main className="flex min-h-dvh flex-col justify-center gap-6 px-6 py-10">
      <div className="text-center">
        <div className="text-6xl">🗺️🍲</div>
        <h1 className="mt-3 text-2xl font-black text-stone-800">世界遺産ごはん旅団</h1>
        <p className="mt-1 text-sm text-stone-600">世界遺産の料理を仲間と作って、地図を埋めよう</p>
      </div>

      <div className="grid grid-cols-2 rounded-xl bg-amber-100 p-1 text-sm font-bold">
        {(["login", "register"] as const).map((m) => (
          <button
            key={m}
            onClick={() => {
              setMode(m);
              setError("");
            }}
            className={`rounded-lg py-2 ${mode === m ? "bg-white text-orange-700 shadow-sm" : "text-stone-600"}`}
          >
            {m === "login" ? "ログイン" : "新規登録"}
          </button>
        ))}
      </div>

      <form onSubmit={submit} className="space-y-4">
        <Field label="ユーザー ID">
          <input className={inputClass} value={id} onChange={(e) => setId(e.target.value)} autoComplete="username" autoCapitalize="none" />
        </Field>
        {mode === "register" && (
          <Field label="表示名" hint="旅団の仲間に見える名前">
            <input className={inputClass} value={displayName} onChange={(e) => setDisplayName(e.target.value)} maxLength={20} />
          </Field>
        )}
        <Field label="パスワード" hint={mode === "register" ? "8 文字以上" : undefined}>
          <input
            className={inputClass}
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            autoComplete={mode === "login" ? "current-password" : "new-password"}
          />
        </Field>
        <ErrorText>{error}</ErrorText>
        <Button type="submit" className="w-full">
          {mode === "login" ? "ログイン" : "登録して始める"}
        </Button>
      </form>

      <p className="rounded-xl bg-white p-3 text-xs text-stone-500">
        試作のお試し用：ユーザー ID <b>demo</b>、パスワード <b>demo1234</b>（ほかに kenta / kenta1234 など）
      </p>
    </main>
  );
}
