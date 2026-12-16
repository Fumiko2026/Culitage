import { act, fireEvent, render, screen, waitFor } from "@testing-library/react";
import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import LoginPage from "@/app/login/page";
import { ApiError } from "./api";
import { AuthProvider, failure, rememberAfterLogin, takeAfterLogin } from "./auth";

const replace = vi.fn();
vi.mock("next/navigation", () => ({ useRouter: () => ({ replace }) }));

const problem = (status: number, code: string, errors?: { field: string; message: string }[]) =>
  new Response(JSON.stringify({ type: "t", title: "タイトル", status, code, errors }), {
    status,
    headers: { "Content-Type": "application/problem+json" },
  });

describe("ログインのあとに戻る画面", () => {
  beforeEach(() => sessionStorage.clear());

  it("覚えた画面に戻り、1 回使うと消える", () => {
    rememberAfterLogin("/join/abc");
    expect(takeAfterLogin()).toBe("/join/abc");
    expect(takeAfterLogin()).toBe("/");
  });

  it("外のサイトには移らない", () => {
    for (const evil of ["//evil.example", "https://evil.example", "javascript:alert(1)"]) {
      rememberAfterLogin(evil);
      expect(takeAfterLogin()).toBe("/");
    }
  });
});

describe("failure", () => {
  it("項目ごとのエラーを集め、ユーザー ID の重複は loginId に入れる", () => {
    const r = failure(
      new ApiError(409, { type: "t", title: "使われています", status: 409, code: "LOGIN_ID_TAKEN" }),
    );
    expect(r.fieldErrors.loginId).toBe("このユーザー ID はすでに使われています");
  });

  it("サーバーに届かないときの文", () => {
    expect(failure(new TypeError("fetch failed")).error).toContain("サーバーにつながりません");
  });
});

describe("ログイン画面", () => {
  beforeEach(() => {
    document.cookie = "XSRF-TOKEN=t; path=/";
    replace.mockReset();
  });
  afterEach(() => vi.unstubAllGlobals());

  it("登録で入力が正しくないと、項目の下にエラーが出る", async () => {
    vi.stubGlobal(
      "fetch",
      vi.fn(async (url: string) =>
        url === "/api/me"
          ? problem(401, "UNAUTHENTICATED")
          : problem(400, "VALIDATION_FAILED", [{ field: "password", message: "8 文字以上にしてください" }]),
      ),
    );
    render(
      <AuthProvider>
        <LoginPage />
      </AuthProvider>,
    );
    fireEvent.click(screen.getByRole("tab", { name: "新規登録" }));
    fireEvent.change(screen.getByLabelText(/ユーザー ID/), { target: { value: "aoi" } });
    fireEvent.change(screen.getByLabelText(/表示名/), { target: { value: "あおい" } });
    fireEvent.change(screen.getByLabelText(/パスワード/), { target: { value: "short" } });
    await act(async () => fireEvent.submit(screen.getByRole("button", { name: "登録して始める" })));
    expect(await screen.findByText("8 文字以上にしてください")).toBeDefined();
    expect(replace).not.toHaveBeenCalled();
  });

  it("ログインできたら、ホームへ移る", async () => {
    const me = { id: "u1", loginId: "demo", displayName: "デモ", avatarUrl: null };
    vi.stubGlobal(
      "fetch",
      vi.fn(async (url: string) =>
        url === "/api/me"
          ? problem(401, "UNAUTHENTICATED")
          : new Response(JSON.stringify(me), { status: 200, headers: { "Content-Type": "application/json" } }),
      ),
    );
    render(
      <AuthProvider>
        <LoginPage />
      </AuthProvider>,
    );
    fireEvent.change(screen.getByLabelText(/ユーザー ID/), { target: { value: "demo" } });
    fireEvent.change(screen.getByLabelText(/パスワード/), { target: { value: "demo1234" } });
    await act(async () => fireEvent.submit(screen.getByRole("button", { name: "ログイン" })));
    await waitFor(() => expect(replace).toHaveBeenCalledWith("/"));
  });
});
