import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";
import { ApiError, api } from "./api";

// fetch を差し替えて、API クライアントの動きを確かめる（CSRF、エラーの変換、204）

type Call = { url: string; init?: RequestInit };

function setup(responder: (call: Call, index: number) => Response) {
  const calls: Call[] = [];
  vi.stubGlobal(
    "fetch",
    vi.fn(async (url: string, init?: RequestInit) => {
      const call = { url, init };
      calls.push(call);
      return responder(call, calls.length - 1);
    }),
  );
  return calls;
}

const json = (body: unknown, status = 200) =>
  new Response(JSON.stringify(body), { status, headers: { "Content-Type": "application/json" } });
const problem = (status: number, code: string, detail?: string) =>
  new Response(JSON.stringify({ type: "t", title: "title", status, code, detail }), {
    status,
    headers: { "Content-Type": "application/problem+json" },
  });

/** 失敗するはずの呼び出しの、ApiError を受け取る */
async function failure(call: Promise<unknown>): Promise<ApiError> {
  try {
    await call;
  } catch (e) {
    if (e instanceof ApiError) return e;
    throw e;
  }
  throw new Error("エラーになるはずが、成功した");
}

function clearCsrfCookie() {
  document.cookie = "XSRF-TOKEN=; expires=Thu, 01 Jan 1970 00:00:00 GMT; path=/";
}

describe("api", () => {
  beforeEach(clearCsrfCookie);
  afterEach(() => vi.unstubAllGlobals());

  it("GET は CSRF トークンを付けず、JSON を返す。クエリの undefined は省く", async () => {
    const calls = setup(() => json({ ok: true }));
    const result = await api.get<{ ok: boolean }>("/me", { query: { limit: 10, before: undefined } });
    expect(result).toEqual({ ok: true });
    expect(calls).toHaveLength(1);
    expect(calls[0].url).toBe("/api/me?limit=10");
    expect((calls[0].init?.headers as Record<string, string>)["X-XSRF-TOKEN"]).toBeUndefined();
  });

  it("POST は、先にトークンを取り（Cookie）、ヘッダーで送る。2 回目からは取り直さない", async () => {
    const calls = setup(({ url }) => {
      if (url === "/api/csrf") {
        document.cookie = "XSRF-TOKEN=tok-1; path=/";
        return new Response(null, { status: 204 });
      }
      return json({ id: "1" }, 201);
    });
    await api.post("/brigades", { name: "A" });
    await api.post("/brigades", { name: "B" });
    expect(calls.map((c) => c.url)).toEqual(["/api/csrf", "/api/brigades", "/api/brigades"]);
    for (const c of calls.slice(1)) {
      expect((c.init?.headers as Record<string, string>)["X-XSRF-TOKEN"]).toBe("tok-1");
    }
    expect(calls[1].init?.body).toBe(JSON.stringify({ name: "A" }));
  });

  it("204 は undefined を返す", async () => {
    document.cookie = "XSRF-TOKEN=t; path=/";
    setup(() => new Response(null, { status: 204 }));
    await expect(api.delete("/posts/1")).resolves.toBeUndefined();
  });

  it("エラーは ApiError にして、code で分岐できる", async () => {
    setup(() => problem(409, "LOGIN_ID_TAKEN", "使われています"));
    const err = await failure(api.get("/x"));
    expect(err.status).toBe(409);
    expect(err.code).toBe("LOGIN_ID_TAKEN");
    expect(err.message).toBe("使われています");
  });

  it("Problem 形式でないエラーは、code が UNKNOWN になる", async () => {
    setup(() => new Response("<html>Bad Gateway</html>", { status: 502 }));
    const err = await failure(api.get("/x"));
    expect(err.status).toBe(502);
    expect(err.code).toBe("UNKNOWN");
  });

  it("CSRF_INVALID のときは、トークンを取り直して 1 回だけやり直す", async () => {
    document.cookie = "XSRF-TOKEN=old; path=/";
    const calls = setup(({ url, init }) => {
      if (url === "/api/csrf") {
        document.cookie = "XSRF-TOKEN=new; path=/";
        return new Response(null, { status: 204 });
      }
      const sent = (init?.headers as Record<string, string>)["X-XSRF-TOKEN"];
      return sent === "new" ? json({ ok: true }) : problem(403, "CSRF_INVALID");
    });
    await expect(api.post("/x", {})).resolves.toEqual({ ok: true });
    expect(calls.map((c) => c.url)).toEqual(["/api/x", "/api/csrf", "/api/x"]);
  });

  it("CSRF_INVALID が続くときは、無限に繰り返さずエラーにする", async () => {
    document.cookie = "XSRF-TOKEN=t; path=/";
    const calls = setup(({ url }) => {
      if (url === "/api/csrf") return new Response(null, { status: 204 });
      return problem(403, "CSRF_INVALID");
    });
    const err = await failure(api.post("/x", {}));
    expect(err.code).toBe("CSRF_INVALID");
    expect(calls.filter((c) => c.url === "/api/x")).toHaveLength(2);
  });
});
