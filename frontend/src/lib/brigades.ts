import type { components } from "@/api/schema";
import { api } from "@/lib/api";

// 旅団・団員・招待リンクの API（docs/api/openapi.yaml の brigades、invites）

type S = components["schemas"];
export type BrigadeSummary = S["BrigadeSummary"];
export type Brigade = S["Brigade"];
export type Member = S["Member"];
export type Invite = S["Invite"];
export type InvitePreview = S["InvitePreview"];
export type Topic = S["Topic"];

export const brigadesApi = {
  list: () => api.get<BrigadeSummary[]>("/brigades"),
  create: (name: string) => api.post<Brigade>("/brigades", { name }),
  get: (id: string) => api.get<Brigade>(`/brigades/${id}`),
  rename: (id: string, name: string) => api.patch<Brigade>(`/brigades/${id}`, { name }),
  remove: (id: string) => api.delete<void>(`/brigades/${id}`),
  setTopic: (id: string, siteId: number) => api.put<Topic>(`/brigades/${id}/topic`, { siteId }),
  members: (id: string) => api.get<Member[]>(`/brigades/${id}/members`),
  kick: (id: string, userId: string) => api.delete<void>(`/brigades/${id}/members/${userId}`),
  leave: (id: string) => api.post<void>(`/brigades/${id}/leave`),
  invites: (id: string) => api.get<Invite[]>(`/brigades/${id}/invites`),
  createInvite: (id: string) => api.post<Invite>(`/brigades/${id}/invites`),
  revokeInvite: (id: string, inviteId: string) => api.post<void>(`/brigades/${id}/invites/${inviteId}/revoke`),
  openInvite: (inviteId: string) => api.get<InvitePreview>(`/invites/${inviteId}`),
  acceptInvite: (inviteId: string) => api.post<BrigadeSummary>(`/invites/${inviteId}/accept`),
};

/** 招待リンクの URL（画面の /join/{id}） */
export function inviteUrl(origin: string, inviteId: string): string {
  return `${origin}/join/${inviteId}`;
}

/** 日付（例：2026/12/23）。表示は日本時間 */
export function formatDate(iso: string): string {
  return new Intl.DateTimeFormat("ja-JP", { timeZone: "Asia/Tokyo", year: "numeric", month: "numeric", day: "numeric" })
    .format(new Date(iso));
}
