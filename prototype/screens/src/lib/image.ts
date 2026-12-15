"use client";

export const MAX_PHOTO_BYTES = 10 * 1024 * 1024; // 1 枚 10MB まで（FR-POST-06）
export const PHOTO_TYPES = ["image/jpeg", "image/png", "image/webp"];

/**
 * 写真をブラウザで縮小する（開発プランの「画像の縮小」）。
 * 長い辺を maxSize px にして JPEG にする。スマホの写真（数 MB）が 100〜300KB 程度になる。
 */
export async function resizeImage(file: File, maxSize = 1280, quality = 0.82): Promise<string> {
  const bitmap = await createImageBitmap(file);
  const scale = Math.min(1, maxSize / Math.max(bitmap.width, bitmap.height));
  const canvas = document.createElement("canvas");
  canvas.width = Math.round(bitmap.width * scale);
  canvas.height = Math.round(bitmap.height * scale);
  canvas.getContext("2d")!.drawImage(bitmap, 0, 0, canvas.width, canvas.height);
  bitmap.close();
  return canvas.toDataURL("image/jpeg", quality);
}

export function checkPhoto(file: File): string | null {
  if (!PHOTO_TYPES.includes(file.type)) return `${file.name}：JPEG、PNG、WebP の写真を選んでください`;
  if (file.size > MAX_PHOTO_BYTES) return `${file.name}：1 枚 10MB までです`;
  return null;
}
