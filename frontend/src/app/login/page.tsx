"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Button, ErrorText, Field, inputClass } from "@/components/ui";
import { takeAfterLogin, useAuth } from "@/lib/auth";

// 画面 1：ログイン／新規登録（FR-AUTH-01、02）
export default function LoginPage() {
  const { status, login, signUp } = useAuth();
  const router = useRouter();
  const [mode, setMode] = useState<"login" | "signup">("login");
  const [loginId, setLoginId] = useState("");
  const [password, setPassword] = useState("");
  const [displayName, setDisplayName] = useState("");
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [sending, setSending] = useState(false);

  // すでにログインしていれば、ホームへ
  useEffect(() => {
    if (status === "authenticated") router.replace(takeAfterLogin());
  }, [status, router]);

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    setSending(true);
    const r = mode === "login" ? await login(loginId.trim(), password) : await signUp(loginId.trim(), password, displayName);
    setSending(false);
    if (!r.ok) {
      setError(r.error);
      setFieldErrors(r.fieldErrors);
    }
    // 成功したら、上の useEffect が移す
  }

  return (
    <main className="flex min-h-dvh flex-col justify-center gap-6 px-6 py-10">
      <div className="text-center">
        <div className="text-6xl" aria-hidden>
          🗺️🍲
        </div>
        <h1 className="mt-3 text-2xl font-black text-stone-800">世界遺産ごはん旅団</h1>
        <p className="mt-1 text-sm text-stone-600">世界遺産の料理を仲間と作って、地図を埋めよう</p>
      </div>

      <div role="tablist" className="grid grid-cols-2 rounded-xl bg-amber-100 p-1 text-sm font-bold">
        {(["login", "signup"] as const).map((m) => (
          <button
            key={m}
            type="button"
            role="tab"
            aria-selected={mode === m}
            onClick={() => {
              setMode(m);
              setError("");
              setFieldErrors({});
            }}
            className={`rounded-lg py-2 ${mode === m ? "bg-white text-orange-700 shadow-sm" : "text-stone-600"}`}
          >
            {m === "login" ? "ログイン" : "新規登録"}
          </button>
        ))}
      </div>

      <form onSubmit={submit} className="space-y-4">
        <Field label="ユーザー ID" hint={mode === "signup" ? "半角の英数字と _ で 3〜20 文字" : undefined} error={fieldErrors.loginId}>
          <input
            className={inputClass}
            value={loginId}
            onChange={(e) => setLoginId(e.target.value)}
            autoComplete="username"
            autoCapitalize="none"
            required
          />
        </Field>
        {mode === "signup" && (
          <Field label="表示名" hint="旅団の仲間に見える名前（20 文字まで）" error={fieldErrors.displayName}>
            <input
              className={inputClass}
              value={displayName}
              onChange={(e) => setDisplayName(e.target.value)}
              maxLength={20}
              required
            />
          </Field>
        )}
        <Field label="パスワード" hint={mode === "signup" ? "8 文字以上" : undefined} error={fieldErrors.password}>
          <input
            className={inputClass}
            type="password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            autoComplete={mode === "login" ? "current-password" : "new-password"}
            required
          />
        </Field>
        <ErrorText>{error}</ErrorText>
        <Button type="submit" className="w-full" disabled={sending}>
          {mode === "login" ? "ログイン" : "登録して始める"}
        </Button>
      </form>
    </main>
  );
}
