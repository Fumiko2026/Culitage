"use client";

import { useState } from "react";
import { failure } from "@/lib/auth";
import { checkPhoto, resizeImage, uploadPhoto, type Photo } from "@/lib/photos";
import type { PostInput } from "@/lib/posts";
import { Button, ErrorText, Field, inputClass } from "./ui";

const MAX_PHOTOS = 4;

/** 写真は、選んだらすぐ小さくしてアップロードする（投稿を押したときに待たなくてよいように） */
type PhotoSlot = { key: string; photo?: Photo; preview: string; error?: string };

// 画面 6 の入力欄（作成と編集で共通。FR-POST-01、02）
export function PostForm({
  initial,
  submitLabel,
  onSubmit,
}: {
  initial?: { dishName: string; memo: string; recipe: string; referenceUrl: string | null; photos: Photo[] };
  submitLabel: string;
  /** 送る。エラーなら、項目ごとのエラーを返す */
  onSubmit: (input: PostInput) => Promise<{ error: string; fieldErrors: Record<string, string> } | null>;
}) {
  const [slots, setSlots] = useState<PhotoSlot[]>(
    () => initial?.photos.map((p) => ({ key: p.id, photo: p, preview: p.url })) ?? [],
  );
  const [dishName, setDishName] = useState(initial?.dishName ?? "");
  const [memo, setMemo] = useState(initial?.memo ?? "");
  const [recipe, setRecipe] = useState(initial?.recipe ?? "");
  const [referenceUrl, setReferenceUrl] = useState(initial?.referenceUrl ?? "");
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState<Record<string, string>>({});
  const [sending, setSending] = useState(false);
  const uploading = slots.some((s) => !s.photo && !s.error);

  async function addPhotos(files: FileList | null) {
    if (!files) return;
    setError("");
    const room = MAX_PHOTOS - slots.length;
    const picked = [...files].slice(0, room);
    const problems = picked.map(checkPhoto).filter(Boolean);
    if (problems.length) return setError(problems.join("\n"));
    if (files.length > room) setError(`写真は ${MAX_PHOTOS} 枚までです`);

    const added = picked.map((f) => ({ key: crypto.randomUUID(), preview: URL.createObjectURL(f), file: f }));
    setSlots((s) => [...s, ...added.map(({ key, preview }) => ({ key, preview }))]);
    await Promise.all(
      added.map(async ({ key, file }) => {
        try {
          const photo = await uploadPhoto(await resizeImage(file), "post");
          setSlots((s) => s.map((x) => (x.key === key ? { ...x, photo } : x)));
        } catch (e) {
          const message = e instanceof Error && !("code" in e) ? e.message : failure(e).error;
          setSlots((s) => s.map((x) => (x.key === key ? { ...x, error: message } : x)));
        }
      }),
    );
  }

  function move(i: number, d: -1 | 1) {
    setSlots((s) => {
      const next = [...s];
      [next[i], next[i + d]] = [next[i + d], next[i]];
      return next;
    });
  }

  async function submit(e: React.FormEvent) {
    e.preventDefault();
    const ready = slots.filter((s) => s.photo);
    if (ready.length === 0) return setError("写真を 1 枚以上えらんでください");
    setSending(true);
    const r = await onSubmit({
      dishName,
      memo,
      recipe,
      referenceUrl: referenceUrl.trim() || null,
      photoIds: ready.map((s) => s.photo!.id),
    });
    if (r) {
      setError(r.error);
      setFieldErrors(r.fieldErrors);
      setSending(false);
    }
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      <div>
        <span className="mb-1 block text-sm font-bold text-stone-700">
          写真（{slots.length}/{MAX_PHOTOS} 枚）<span className="text-red-600">＊</span>
        </span>
        <div className="grid grid-cols-4 gap-2">
          {slots.map((s, i) => (
            <div key={s.key} className="relative">
              {/* 選んだ写真のその場の表示と、署名付き URL（期限つき）なので、Next.js の画像の最適化は使わない */}
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img
                src={s.preview}
                alt={`${i + 1} 枚目`}
                className={`aspect-square w-full rounded-lg object-cover ${s.photo ? "" : "opacity-50"}`}
              />
              {!s.photo && !s.error && (
                <span className="absolute inset-0 flex items-center justify-center text-[10px] font-bold">送信中…</span>
              )}
              {s.error && (
                <span className="absolute inset-0 flex items-center justify-center rounded-lg bg-red-50/90 p-1 text-center text-[10px] font-bold text-red-700">
                  送れませんでした
                </span>
              )}
              <button
                type="button"
                onClick={() => setSlots(slots.filter((x) => x.key !== s.key))}
                className="absolute -top-1.5 -right-1.5 h-6 w-6 rounded-full bg-stone-800 text-xs text-white"
                aria-label={`${i + 1} 枚目の写真を外す`}
              >
                ✕
              </button>
              {slots.length > 1 && (
                <div className="mt-1 flex justify-center gap-1 text-xs">
                  <button type="button" disabled={i === 0} onClick={() => move(i, -1)} aria-label={`${i + 1} 枚目を前へ`} className="disabled:opacity-30">
                    ◀
                  </button>
                  <button type="button" disabled={i === slots.length - 1} onClick={() => move(i, 1)} aria-label={`${i + 1} 枚目を後ろへ`} className="disabled:opacity-30">
                    ▶
                  </button>
                </div>
              )}
            </div>
          ))}
          {slots.length < MAX_PHOTOS && (
            <label className="flex aspect-square cursor-pointer flex-col items-center justify-center rounded-lg border-2 border-dashed border-orange-300 bg-orange-50 text-orange-700">
              <span className="text-2xl" aria-hidden>
                📷
              </span>
              <span className="text-[10px] font-bold">撮る・選ぶ</span>
              {/* スマホでは「写真を撮る」と「ライブラリから選ぶ」が出る */}
              <input
                type="file"
                accept="image/jpeg,image/png,image/webp"
                multiple
                className="sr-only"
                aria-label="写真を追加"
                onChange={(e) => {
                  void addPhotos(e.target.files);
                  e.target.value = "";
                }}
              />
            </label>
          )}
        </div>
        <span className="mt-1 block text-xs text-stone-500">
          JPEG・PNG・WebP、1 枚 10MB まで。送る前にブラウザで小さくします。1 枚目が一覧に出ます
        </span>
      </div>

      <Field label="料理名 ＊" error={fieldErrors.dishName}>
        <input className={inputClass} value={dishName} onChange={(e) => setDishName(e.target.value)} maxLength={60} placeholder="例：パエリア" required />
      </Field>
      <Field label="ひとことメモ" error={fieldErrors.memo}>
        <textarea className={inputClass} rows={2} value={memo} onChange={(e) => setMemo(e.target.value)} maxLength={300} placeholder="作ってみた感想など" />
      </Field>
      <Field label="作り方（任意）" error={fieldErrors.recipe}>
        <textarea className={inputClass} rows={4} value={recipe} onChange={(e) => setRecipe(e.target.value)} maxLength={3000} placeholder="材料や手順" />
      </Field>
      <Field label="参考にしたレシピの URL（任意）" hint="外部サイトのレシピの本文は載せず、リンクだけにします" error={fieldErrors.referenceUrl}>
        <input
          className={inputClass}
          type="url"
          inputMode="url"
          value={referenceUrl}
          onChange={(e) => setReferenceUrl(e.target.value)}
          placeholder="https://..."
        />
      </Field>

      <ErrorText>{fieldErrors.photoIds ?? error}</ErrorText>
      <Button type="submit" disabled={sending || uploading} className="w-full">
        {uploading ? "写真を送っています…" : submitLabel}
      </Button>
    </form>
  );
}
