"use client";

import { useRouter } from "next/navigation";
import { useEffect, useState } from "react";
import { Button, ErrorText, Field, inputClass } from "@/components/ui";
import { takeAfterLogin, useAuth, type AuthResult } from "@/lib/auth";

// 登録しないで試すための、みんなで使うアカウント（FR-AUTH-04）。公開の値で、秘密ではない。
// バックエンドの Guest.java と同じ値にする
const GUEST = { loginId: "culitage_guest", password: "sekai-gohan" };

// 画面 1：ログイン／新規登録（FR-AUTH-01、02、04）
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

  async function send(action: () => Promise<AuthResult>) {
    setSending(true);
    const r = await action();
    setSending(false);
    if (!r.ok) {
      setError(r.error);
      setFieldErrors(r.fieldErrors);
    }
    // 成功したら、上の useEffect が移す
  }

  function submit(e: React.FormEvent) {
    e.preventDefault();
    void send(() => (mode === "login" ? login(loginId.trim(), password) : signUp(loginId.trim(), password, displayName)));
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

      <section aria-labelledby="guest-title" className="rounded-2xl border border-amber-200 bg-white p-4 text-sm text-stone-700">
        <h2 id="guest-title" className="font-bold text-stone-800">
          👀 登録しないで試す
        </h2>
        <p className="mt-1">見本の旅団で、地図や投稿を試せます。みんなで使うアカウントなので、毎日最初の状態に戻ります。</p>
        <dl className="mt-2 grid grid-cols-[auto_1fr] gap-x-3 gap-y-1">
          <dt>ユーザー ID</dt>
          <dd className="font-mono font-bold">{GUEST.loginId}</dd>
          <dt>パスワード</dt>
          <dd className="font-mono font-bold">{GUEST.password}</dd>
        </dl>
        <Button
          variant="secondary"
          className="mt-3 w-full"
          disabled={sending}
          onClick={() => void send(() => login(GUEST.loginId, GUEST.password))}
        >
          ゲストで試す
        </Button>
      </section>
    </main>
  );
}
