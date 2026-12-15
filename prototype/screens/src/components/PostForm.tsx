"use client";

import { useState } from "react";
import { checkPhoto, resizeImage } from "@/lib/image";
import type { PostInput } from "@/lib/mock-store";
import { Button, ErrorText, Field, inputClass } from "./ui";

const MAX_PHOTOS = 4;

export function PostForm({
  initial,
  submitLabel,
  onSubmit,
}: {
  initial?: PostInput;
  submitLabel: string;
  onSubmit: (input: PostInput) => void;
}) {
  const [photos, setPhotos] = useState<string[]>(initial?.photos ?? []);
  const [dishName, setDishName] = useState(initial?.dishName ?? "");
  const [memo, setMemo] = useState(initial?.memo ?? "");
  const [recipe, setRecipe] = useState(initial?.recipe ?? "");
  const [refUrl, setRefUrl] = useState(initial?.refUrl ?? "");
  const [error, setError] = useState("");
  const [busy, setBusy] = useState(false);

  async function addPhotos(files: FileList | null) {
    if (!files) return;
    setError("");
    const room = MAX_PHOTOS - photos.length;
    const picked = [...files].slice(0, room);
    const problems = picked.map(checkPhoto).filter(Boolean);
    if (problems.length) {
      setError(problems.join("\n"));
      return;
    }
    if (files.length > room) setError(`写真は ${MAX_PHOTOS} 枚までです`);
    setBusy(true);
    try {
      const resized = await Promise.all(picked.map((f) => resizeImage(f)));
      setPhotos((p) => [...p, ...resized]);
    } catch {
      setError("写真を読み込めませんでした");
    } finally {
      setBusy(false);
    }
  }

  function submit(e: React.FormEvent) {
    e.preventDefault();
    if (photos.length === 0) return setError("写真を 1 枚以上選んでください");
    if (!dishName.trim()) return setError("料理名を入れてください");
    if (refUrl && !/^https?:\/\//.test(refUrl)) return setError("参考 URL は http:// か https:// で始まる URL にしてください");
    onSubmit({ photos, dishName: dishName.trim(), memo: memo.trim(), recipe: recipe.trim(), refUrl: refUrl.trim() });
  }

  return (
    <form onSubmit={submit} className="space-y-4">
      <div>
        <span className="mb-1 block text-sm font-bold text-stone-700">
          写真（{photos.length}/{MAX_PHOTOS} 枚）<span className="text-red-600">＊</span>
        </span>
        <div className="grid grid-cols-4 gap-2">
          {photos.map((src, i) => (
            <div key={i} className="relative">
              {/* eslint-disable-next-line @next/next/no-img-element */}
              <img src={src} alt={`${i + 1} 枚目`} className="aspect-square w-full rounded-lg object-cover" />
              <button
                type="button"
                onClick={() => setPhotos(photos.filter((_, j) => j !== i))}
                className="absolute -top-1.5 -right-1.5 h-6 w-6 rounded-full bg-stone-800 text-xs text-white"
                aria-label={`${i + 1} 枚目の写真を外す`}
              >
                ✕
              </button>
            </div>
          ))}
          {photos.length < MAX_PHOTOS && (
            <label className="flex aspect-square cursor-pointer flex-col items-center justify-center rounded-lg border-2 border-dashed border-orange-300 bg-orange-50 text-orange-700">
              <span className="text-2xl">📷</span>
              <span className="text-[10px] font-bold">{busy ? "読み込み中" : "撮る・選ぶ"}</span>
              {/* スマホでは「写真を撮る」と「ライブラリから選ぶ」が出る */}
              <input
                type="file"
                accept="image/jpeg,image/png,image/webp"
                multiple
                className="sr-only"
                onChange={(e) => {
                  addPhotos(e.target.files);
                  e.target.value = "";
                }}
              />
            </label>
          )}
        </div>
        <span className="mt-1 block text-xs text-stone-500">JPEG・PNG・WebP、1 枚 10MB まで。送る前にブラウザで小さくします</span>
      </div>

      <Field label="料理名 ＊">
        <input className={inputClass} value={dishName} onChange={(e) => setDishName(e.target.value)} maxLength={60} placeholder="例：パエリア" />
      </Field>
      <Field label="ひとことメモ">
        <textarea className={inputClass} rows={2} value={memo} onChange={(e) => setMemo(e.target.value)} maxLength={300} placeholder="作ってみた感想など" />
      </Field>
      <Field label="作り方（任意）">
        <textarea className={inputClass} rows={4} value={recipe} onChange={(e) => setRecipe(e.target.value)} maxLength={3000} placeholder="材料や手順" />
      </Field>
      <Field label="参考にしたレシピの URL（任意）" hint="外部サイトのレシピの本文は載せず、リンクだけにします">
        <input className={inputClass} type="url" inputMode="url" value={refUrl} onChange={(e) => setRefUrl(e.target.value)} placeholder="https://..." />
      </Field>

      <ErrorText>{error}</ErrorText>
      <Button type="submit" disabled={busy} className="w-full">
        {submitLabel}
      </Button>
    </form>
  );
}
