"use client";

import { createContext, useCallback, useContext, useEffect, useMemo, useRef, useState, type ReactNode } from "react";
import type { components } from "@/api/schema";
import { ApiError, api } from "@/lib/api";

// ログイン状態。サーバー（Spring Boot）のセッションが正で、画面は GET /api/me で確かめる。
// docs/api/openapi.yaml の auth（signup、login、logout、me）に対応する。

export type Me = components["schemas"]["Me"];

export type AuthResult =
  | { ok: true }
  | {
      ok: false;
      /** 画面に出すメッセージ */
      error: string;
      /** 項目ごとのエラー（入力検証のとき。ユーザー ID の重複も loginId に入れる） */
      fieldErrors: Record<string, string>;
    };

type AuthContextValue = {
  /** loading：確かめている途中。anonymous：ログインしていない */
  status: "loading" | "authenticated" | "anonymous";
  me: Me | null;
  login: (loginId: string, password: string) => Promise<AuthResult>;
  signUp: (loginId: string, password: string, displayName: string) => Promise<AuthResult>;
  logout: () => Promise<void>;
  /** プロフィールを変える。avatarPhotoId は、アップロードした画像の ID（null で外す） */
  updateProfile: (patch: { displayName?: string; avatarPhotoId?: string | null }) => Promise<AuthResult>;
};

const AuthContext = createContext<AuthContextValue | null>(null);

export function failure(e: unknown): AuthResult & { ok: false } {
  if (e instanceof ApiError) {
    const fieldErrors: Record<string, string> = {};
    for (const fe of e.problem?.errors ?? []) fieldErrors[fe.field] = fe.message;
    if (e.code === "LOGIN_ID_TAKEN") fieldErrors.loginId = "このユーザー ID はすでに使われています";
    return { ok: false, error: e.problem?.title ?? e.message, fieldErrors };
  }
  // fetch 自体の失敗（サーバーに届かない）
  return { ok: false, error: "サーバーにつながりません。しばらくしてからもう一度お試しください", fieldErrors: {} };
}

export function AuthProvider({ children }: { children: ReactNode }) {
  const [me, setMe] = useState<Me | null>(null);
  const [status, setStatus] = useState<AuthContextValue["status"]>("loading");
  // ログイン・登録・ログアウトをしたか。したあとに、最初の確かめの結果が遅れて返ってきても、上書きしない
  const changedByUser = useRef(false);

  // 最初に、サーバーのセッションを確かめる（401 なら、ログインしていない）
  useEffect(() => {
    let cancelled = false;
    api
      .get<Me>("/me")
      .then((m) => {
        if (cancelled || changedByUser.current) return;
        setMe(m);
        setStatus("authenticated");
      })
      .catch(() => {
        if (cancelled || changedByUser.current) return;
        setMe(null);
        setStatus("anonymous");
      });
    return () => {
      cancelled = true;
    };
  }, []);

  const enter = useCallback((m: Me) => {
    changedByUser.current = true;
    setMe(m);
    setStatus("authenticated");
  }, []);

  const login = useCallback<AuthContextValue["login"]>(
    async (loginId, password) => {
      try {
        enter(await api.post<Me>("/auth/login", { loginId, password }));
        return { ok: true };
      } catch (e) {
        return failure(e);
      }
    },
    [enter],
  );

  const signUp = useCallback<AuthContextValue["signUp"]>(
    async (loginId, password, displayName) => {
      try {
        enter(await api.post<Me>("/auth/signup", { loginId, password, displayName }));
        return { ok: true };
      } catch (e) {
        return failure(e);
      }
    },
    [enter],
  );

  const logout = useCallback(async () => {
    try {
      await api.post("/auth/logout");
    } catch {
      // サーバーに届かなくても、画面はログアウトした状態にする（セッションはサーバーで期限切れになる）
    }
    changedByUser.current = true;
    setMe(null);
    setStatus("anonymous");
  }, []);

  const updateProfile = useCallback<AuthContextValue["updateProfile"]>(async (patch) => {
    try {
      setMe(await api.patch<Me>("/me", patch));
      return { ok: true };
    } catch (e) {
      // セッションが切れていたら、ログインしていない状態にする
      if (e instanceof ApiError && e.code === "UNAUTHENTICATED") {
        setMe(null);
        setStatus("anonymous");
      }
      return failure(e);
    }
  }, []);

  const value = useMemo(
    () => ({ status, me, login, signUp, logout, updateProfile }),
    [status, me, login, signUp, logout, updateProfile],
  );
  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth(): AuthContextValue {
  const ctx = useContext(AuthContext);
  if (!ctx) throw new Error("useAuth は AuthProvider の内側で使ってください");
  return ctx;
}

/** ログインのあとに戻る画面（招待リンクから来たときだけ使う。sessionStorage に入れる） */
const AFTER_LOGIN_KEY = "culitage-after-login";

export function rememberAfterLogin(path: string) {
  sessionStorage.setItem(AFTER_LOGIN_KEY, path);
}

/** ログインのあとに移る画面。外のサイトへは移らない（/ で始まり、// で始まらないものだけ） */
export function takeAfterLogin(): string {
  const next = sessionStorage.getItem(AFTER_LOGIN_KEY);
  sessionStorage.removeItem(AFTER_LOGIN_KEY);
  return next && next.startsWith("/") && !next.startsWith("//") && next !== "/login" ? next : "/";
}
