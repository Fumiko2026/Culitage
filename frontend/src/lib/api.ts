import type { components } from "@/api/schema";

// バックエンド API の呼び出し（docs/api-design.md、docs/api/openapi.yaml）。ブラウザから使う。
// - 同一オリジンの `/api` を呼ぶ（開発では next.config.ts の rewrites が Spring Boot へ、本番は ALB が振り分ける）
// - 状態を変える API（POST・PUT・PATCH・DELETE）には、CSRF トークン（Cookie の XSRF-TOKEN の値）を、ヘッダー X-XSRF-TOKEN で付ける
// - エラーは Problem Details（`code` で分岐する）を ApiError にして投げる

export type Problem = components["schemas"]["Problem"];
export type ErrorCode = Problem["code"];

/** API が返したエラー。画面は、`status` ではなく `code` で分岐する。 */
export class ApiError extends Error {
  readonly status: number;
  readonly code: ErrorCode | "UNKNOWN";
  readonly problem: Problem | null;

  constructor(status: number, problem: Problem | null) {
    super(problem?.detail ?? problem?.title ?? `HTTP ${status}`);
    this.name = "ApiError";
    this.status = status;
    this.code = problem?.code ?? "UNKNOWN";
    this.problem = problem;
  }
}

const BASE = "/api";
const CSRF_COOKIE = "XSRF-TOKEN";
const CSRF_HEADER = "X-XSRF-TOKEN";

type Method = "GET" | "POST" | "PUT" | "PATCH" | "DELETE";

export type RequestOptions = {
  /** JSON にして送る */
  body?: unknown;
  /** クエリ文字列（undefined は省かれる） */
  query?: Record<string, string | number | undefined>;
  signal?: AbortSignal;
};

function readCookie(name: string): string | null {
  for (const part of document.cookie.split("; ")) {
    const eq = part.indexOf("=");
    if (eq > 0 && part.slice(0, eq) === name) return decodeURIComponent(part.slice(eq + 1));
  }
  return null;
}

async function csrfToken(refresh = false): Promise<string> {
  const existing = refresh ? null : readCookie(CSRF_COOKIE);
  if (existing) return existing;
  const res = await fetch(`${BASE}/csrf`, { credentials: "same-origin" });
  if (!res.ok) throw new ApiError(res.status, null);
  const token = readCookie(CSRF_COOKIE);
  if (!token) throw new Error("CSRF トークンの Cookie を受け取れませんでした");
  return token;
}

function buildUrl(path: string, query?: RequestOptions["query"]): string {
  const params = new URLSearchParams();
  for (const [k, v] of Object.entries(query ?? {})) if (v !== undefined) params.set(k, String(v));
  const qs = params.toString();
  return `${BASE}${path}${qs ? `?${qs}` : ""}`;
}

async function parseProblem(res: Response): Promise<Problem | null> {
  try {
    const json = await res.json();
    return json && typeof json === "object" && "code" in json ? (json as Problem) : null;
  } catch {
    return null;
  }
}

async function send(method: Method, path: string, opts: RequestOptions, retried: boolean): Promise<Response> {
  const headers: Record<string, string> = { Accept: "application/json" };
  if (opts.body !== undefined) headers["Content-Type"] = "application/json";
  if (method !== "GET") headers[CSRF_HEADER] = await csrfToken(retried);
  const res = await fetch(buildUrl(path, opts.query), {
    method,
    headers,
    body: opts.body !== undefined ? JSON.stringify(opts.body) : undefined,
    credentials: "same-origin",
    signal: opts.signal,
  });
  // CSRF トークンが古い（セッション切れなど）ときは、取り直して 1 回だけやり直す
  if (res.status === 403 && method !== "GET" && !retried) {
    const problem = await parseProblem(res.clone());
    if (problem?.code === "CSRF_INVALID") return send(method, path, opts, true);
  }
  return res;
}

async function request<T>(method: Method, path: string, opts: RequestOptions = {}): Promise<T> {
  const res = await send(method, path, opts, false);
  if (!res.ok) throw new ApiError(res.status, await parseProblem(res));
  if (res.status === 204) return undefined as T;
  return (await res.json()) as T;
}

export const api = {
  get: <T>(path: string, opts?: Omit<RequestOptions, "body">) => request<T>("GET", path, opts),
  post: <T>(path: string, body?: unknown, opts?: Omit<RequestOptions, "body">) =>
    request<T>("POST", path, { ...opts, body }),
  put: <T>(path: string, body?: unknown, opts?: Omit<RequestOptions, "body">) =>
    request<T>("PUT", path, { ...opts, body }),
  patch: <T>(path: string, body?: unknown, opts?: Omit<RequestOptions, "body">) =>
    request<T>("PATCH", path, { ...opts, body }),
  delete: <T>(path: string, opts?: Omit<RequestOptions, "body">) => request<T>("DELETE", path, opts),
};
