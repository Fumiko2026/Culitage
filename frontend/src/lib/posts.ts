import type { components } from "@/api/schema";
import { api } from "@/lib/api";

// ごはん投稿の API（docs/api/openapi.yaml の posts）

type S = components["schemas"];
export type Post = S["Post"];
export type CreatedPost = S["CreatedPost"];
export type PostPage = S["PostPage"];
export type PostInput = { dishName: string; memo: string; recipe: string; referenceUrl: string | null; photoIds: string[] };

export const postsApi = {
  list: (brigadeId: string, opts: { siteId?: number; before?: string; limit?: number } = {}) =>
    api.get<PostPage>(`/brigades/${brigadeId}/posts`, { query: opts }),
  create: (brigadeId: string, siteId: number, input: PostInput) =>
    api.post<CreatedPost>(`/brigades/${brigadeId}/posts`, { siteId, ...input }),
  get: (postId: string) => api.get<Post>(`/posts/${postId}`),
  update: (postId: string, input: PostInput) => api.patch<Post>(`/posts/${postId}`, input),
  remove: (postId: string) => api.delete<void>(`/posts/${postId}`),
};
