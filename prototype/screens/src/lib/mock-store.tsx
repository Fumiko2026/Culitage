"use client";

// 試作のデータ置き場。バックエンドの代わりに、ブラウザの localStorage に保存する。
// Phase 7 で API につなぐときは、ここの操作が API の呼び出しに置き換わる。

import { createContext, use, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { browser } from "react-dom";
import { createSeed } from "./seed";
import type { Brigade, MockState, Post, User } from "./types";

const STORAGE_KEY = "culitage-prototype-v1";
const INVITE_DAYS = 7;

const newId = (prefix: string) => `${prefix}${Date.now().toString(36)}${Math.random().toString(36).slice(2, 6)}`;
const now = () => new Date().toISOString();

type Result = { ok: true } | { ok: false; error: string };
const fail = (error: string): Result => ({ ok: false, error });
const OK: Result = { ok: true };

export type PostInput = Pick<Post, "dishName" | "memo" | "recipe" | "refUrl" | "photos">;

type Store = {
  state: MockState;
  me: User | null;
  userById: (id: string) => User | undefined;
  // 認証（FR-AUTH）
  register: (id: string, password: string, displayName: string) => Result;
  login: (id: string, password: string) => Result;
  logout: () => void;
  updateProfile: (displayName: string, avatar: string | null) => void;
  // 旅団（FR-TEAM）
  createBrigade: (name: string) => string;
  renameBrigade: (brigadeId: string, name: string) => void;
  deleteBrigade: (brigadeId: string) => void;
  createInvite: (brigadeId: string) => string;
  revokeInvite: (brigadeId: string, token: string) => void;
  findInvite: (token: string) => { brigade: Brigade; valid: boolean } | null;
  joinByInvite: (token: string) => Result & { brigadeId?: string };
  kick: (brigadeId: string, userId: string) => void;
  leave: (brigadeId: string) => void;
  setTopic: (brigadeId: string, siteId: number) => void;
  // ごはん投稿（FR-POST）
  createPost: (brigadeId: string, siteId: number, input: PostInput) => string;
  updatePost: (postId: string, input: PostInput) => void;
  deletePost: (postId: string) => void;
  resetData: () => void;
};

const StoreContext = createContext<Store | null>(null);

function loadState(): MockState {
  try {
    const saved = localStorage.getItem(STORAGE_KEY);
    if (saved) return JSON.parse(saved) as MockState;
  } catch {
    // 壊れていたら作り直す
  }
  return createSeed();
}

export function MockStoreProvider({ children }: { children: React.ReactNode }) {
  use(browser("試作のデータはブラウザの localStorage にある"));
  const [state, setState] = useState<MockState>(loadState);

  useEffect(() => {
    try {
      localStorage.setItem(STORAGE_KEY, JSON.stringify(state));
    } catch {
      // 写真が多いと localStorage の上限（約 5MB）を超える。試作なので保存をあきらめる
      console.warn("localStorage に保存できませんでした（容量の上限）");
    }
  }, [state]);

  const update = useCallback((fn: (s: MockState) => MockState) => setState(fn), []);
  const meId = state.currentUserId;

  const mapBrigade = useCallback(
    (brigadeId: string, fn: (b: Brigade) => Brigade) =>
      update((s) => ({ ...s, brigades: s.brigades.map((b) => (b.id === brigadeId ? fn(b) : b)) })),
    [update],
  );

  const store = useMemo<Store>(() => {
    const userById = (id: string) => state.users.find((u) => u.id === id);
    const removeMember = (brigadeId: string, userId: string) =>
      update((st) => ({
        ...st,
        brigades: st.brigades.map((b) =>
          b.id === brigadeId ? { ...b, memberIds: b.memberIds.filter((m) => m !== userId) } : b,
        ),
        posts: st.posts.filter((p) => !(p.brigadeId === brigadeId && p.authorId === userId)),
      }));
    const s: Store = {
      state,
      me: meId ? (userById(meId) ?? null) : null,
      userById,

      register(id, password, displayName) {
        if (!/^[a-zA-Z0-9_]{3,20}$/.test(id)) return fail("ユーザー ID は英数字と _ で 3〜20 文字にしてください");
        if (password.length < 8) return fail("パスワードは 8 文字以上にしてください");
        if (!displayName.trim()) return fail("表示名を入れてください");
        if (userById(id)) return fail("このユーザー ID は使われています");
        update((s) => ({
          ...s,
          users: [...s.users, { id, password, displayName: displayName.trim(), avatar: null }],
          currentUserId: id,
        }));
        return OK;
      },
      login(id, password) {
        const u = userById(id);
        if (!u || u.password !== password) return fail("ユーザー ID かパスワードが違います");
        update((s) => ({ ...s, currentUserId: id }));
        return OK;
      },
      logout: () => update((s) => ({ ...s, currentUserId: null })),
      updateProfile: (displayName, avatar) =>
        update((s) => ({ ...s, users: s.users.map((u) => (u.id === meId ? { ...u, displayName, avatar } : u)) })),

      createBrigade(name) {
        const id = newId("b");
        update((s) => ({
          ...s,
          brigades: [
            ...s.brigades,
            { id, name: name.trim(), leaderId: meId!, memberIds: [meId!], topic: null, invites: [], createdAt: now() },
          ],
        }));
        return id;
      },
      renameBrigade: (brigadeId, name) => mapBrigade(brigadeId, (b) => ({ ...b, name: name.trim() })),
      deleteBrigade: (brigadeId) =>
        update((s) => ({
          ...s,
          brigades: s.brigades.filter((b) => b.id !== brigadeId),
          posts: s.posts.filter((p) => p.brigadeId !== brigadeId),
        })),
      createInvite(brigadeId) {
        const token = newId("inv");
        const created = new Date();
        const expires = new Date(created.getTime() + INVITE_DAYS * 24 * 60 * 60 * 1000);
        mapBrigade(brigadeId, (b) => ({
          ...b,
          invites: [
            ...b.invites,
            { token, createdBy: meId!, createdAt: created.toISOString(), expiresAt: expires.toISOString(), revoked: false },
          ],
        }));
        return token;
      },
      revokeInvite: (brigadeId, token) =>
        mapBrigade(brigadeId, (b) => ({
          ...b,
          invites: b.invites.map((i) => (i.token === token ? { ...i, revoked: true } : i)),
        })),
      findInvite(token) {
        for (const b of state.brigades) {
          const inv = b.invites.find((i) => i.token === token);
          if (inv) return { brigade: b, valid: !inv.revoked && new Date(inv.expiresAt) > new Date() };
        }
        return null;
      },
      joinByInvite(token) {
        const found = s.findInvite(token);
        if (!found || !found.valid) return fail("この招待リンクは無効か、期限が切れています");
        if (!found.brigade.memberIds.includes(meId!)) {
          mapBrigade(found.brigade.id, (b) => ({ ...b, memberIds: [...b.memberIds, meId!] }));
        }
        return { ok: true, brigadeId: found.brigade.id };
      },
      // 抜けた・キックされた団員の投稿は、その旅団から消す（2026-12-16 決定）。スタンプも投稿から計算し直される
      kick: (brigadeId, userId) => removeMember(brigadeId, userId),
      leave: (brigadeId) => removeMember(brigadeId, meId!),
      setTopic: (brigadeId, siteId) =>
        mapBrigade(brigadeId, (b) => ({ ...b, topic: { siteId, setBy: meId!, setAt: now() } })),

      createPost(brigadeId, siteId, input) {
        const id = newId("p");
        const t = now();
        update((s) => ({
          ...s,
          posts: [...s.posts, { id, brigadeId, siteId, authorId: meId!, ...input, createdAt: t, updatedAt: t }],
        }));
        return id;
      },
      updatePost: (postId, input) =>
        update((s) => ({
          ...s,
          posts: s.posts.map((p) => (p.id === postId ? { ...p, ...input, updatedAt: now() } : p)),
        })),
      deletePost: (postId) => update((s) => ({ ...s, posts: s.posts.filter((p) => p.id !== postId) })),
      resetData: () => setState({ ...createSeed(), currentUserId: meId }),
    };
    return s;
  }, [state, meId, update, mapBrigade]);

  return <StoreContext value={store}>{children}</StoreContext>;
}

export function useStore(): Store {
  const s = useContext(StoreContext);
  if (!s) throw new Error("MockStoreProvider の外で useStore が呼ばれました");
  return s;
}

/** お題クリア：お題を決めたあとに、その遺産の投稿があるか（FR-TEAM-07）。最初にクリアした投稿を返す */
export function topicClearPost(posts: Post[], brigade: Brigade): Post | null {
  const topic = brigade.topic;
  if (!topic) return null;
  const cleared = posts
    .filter((p) => p.brigadeId === brigade.id && p.siteId === topic.siteId && p.createdAt >= topic.setAt)
    .sort((a, b) => a.createdAt.localeCompare(b.createdAt));
  return cleared[0] ?? null;
}

/** 旅団のスタンプ＝投稿のある遺産（FR-MAP-01、05。表を作らず投稿から計算する） */
export function stampedSiteIds(posts: Post[], brigadeId: string): Set<number> {
  return new Set(posts.filter((p) => p.brigadeId === brigadeId).map((p) => p.siteId));
}
