import { SiteName } from "@/components/SiteName";

// Phase 6 の骨組みの仮のトップページ。Phase 7 で、ログインしていれば旅団一覧、していなければログインへ移す
export default function Home() {
  return (
    <main className="flex min-h-dvh flex-col items-center justify-center gap-4 p-6 text-center">
      <p className="text-5xl" aria-hidden>
        🍲🌏
      </p>
      <h1 className="text-2xl font-bold text-orange-800">世界遺産ごはん旅団</h1>
      <p className="text-stone-600">
        世界遺産の料理を仲間と作って、
        <br />
        旅団の世界地図を埋めよう
      </p>
      <p className="text-sm text-stone-500">
        たとえば <SiteName site={{ id: 1110, nameJa: "マカオ歴史地区", nameEn: "Historic Centre of Macao" }} /> の料理から
      </p>
      <p className="rounded-full bg-orange-100 px-4 py-1 text-sm text-orange-800">ただいま準備中</p>
    </main>
  );
}
