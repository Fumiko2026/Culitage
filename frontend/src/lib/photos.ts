"use client";

import type { components } from "@/api/schema";
import { api } from "@/lib/api";

// 写真のアップロード（docs/api-design.md の 4.1 節）。
// 1. ブラウザで小さくする（長い辺 1280px の JPEG）→ 2. POST /uploads で署名付き POST を受け取る
// → 3. S3 へ直接送る → 4. POST /uploads/{id}/complete でサーバーが中身を確かめる

type S = components["schemas"];
export type Photo = S["Photo"];

export const MAX_PHOTO_BYTES = 10 * 1024 * 1024; // 1 枚 10MB まで（FR-POST-06）
export const PHOTO_TYPES = ["image/jpeg", "image/png", "image/webp"];

/** 選んだファイルが使えるか。使えなければ、理由の文 */
export function checkPhoto(file: File): string | null {
  if (!PHOTO_TYPES.includes(file.type)) return `${file.name}：JPEG、PNG、WebP の写真を選んでください`;
  if (file.size > MAX_PHOTO_BYTES) return `${file.name}：1 枚 10MB までです`;
  return null;
}

/** 写真をブラウザで小さくする。長い辺を maxSize px にして JPEG にする（スマホの写真が 100〜300KB ほどになる） */
export async function resizeImage(file: Blob, maxSize = 1280, quality = 0.82): Promise<Blob> {
  const bitmap = await createImageBitmap(file);
  const scale = Math.min(1, maxSize / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  canvas.getContext("2d")!.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close();
  return new Promise((resolve, reject) =>
    canvas.toBlob((b) => (b ? resolve(b) : reject(new Error("写真を変換できませんでした"))), "image/jpeg", quality),
  );
}

/** 写真をアップロードして、検証済みの写真（ID と見るための URL）を返す */
export async function uploadPhoto(image: Blob, purpose: "post" | "avatar"): Promise<Photo> {
  const ticket = await api.post<S["UploadTicket"]>("/uploads", {
    purpose,
    contentType: image.type,
    sizeBytes: image.size,
  });
  // S3 へは、フォームで直接送る（ファイルは最後の項目）。サーバーは通らない
  const form = new FormData();
  for (const [k, v] of Object.entries(ticket.fields)) form.append(k, v);
  form.append("file", image);
  const res = await fetch(ticket.url, { method: "POST", body: form });
  if (!res.ok) throw new Error("写真を送れませんでした。もう一度お試しください");
  return api.post<Photo>(`/uploads/${ticket.photoId}/complete`);
}
