import type { MockState, Post } from "./types";

/** 料理の写真の代わり（外部の写真は使わない）。絵文字とグラデーションの SVG */
export function placeholderPhoto(emoji: string, from: string, to: string): string {
  const svg = `<svg xmlns="http://www.w3.org/2000/svg" width="600" height="450" viewBox="0 0 600 450">
<defs><linearGradient id="g" x1="0" y1="0" x2="1" y2="1"><stop offset="0" stop-color="${from}"/><stop offset="1" stop-color="${to}"/></linearGradient></defs>
<rect width="600" height="450" fill="url(#g)"/><text x="300" y="270" font-size="180" text-anchor="middle">${emoji}</text></svg>`;
  return "data:image/svg+xml;charset=utf-8," + encodeURIComponent(svg);
}

const day = (d: string, h = 19) => new Date(`${d}T${String(h).padStart(2, "0")}:00:00+09:00`).toISOString();

type SeedPost = [brigadeId: string, siteId: number, authorId: string, dish: string, memo: string, emoji: string, from: string, to: string, date: string];

const SEED_POSTS: SeedPost[] = [
  ["b1", 660, "demo", "柿の葉寿司", "奈良の旅を思い出して。葉っぱの香りがいい！", "🍣", "#fde68a", "#86efac", "2026-11-02"],
  ["b1", 688, "kenta", "湯豆腐", "京都の冬といえばこれ。昆布だしで。", "🍲", "#e0f2fe", "#fef3c7", "2026-11-05"],
  ["b1", 91, "misaki", "カルボナーラ", "生クリームなしのローマ風に挑戦", "🍝", "#fef9c3", "#fed7aa", "2026-11-09"],
  ["b1", 600, "yuto", "クロックムッシュ", "セーヌ河岸のカフェ気分", "🥪", "#fde68a", "#fca5a5", "2026-11-12"],
  ["b1", 320, "demo", "パエリア", "フライパンで作れた。おこげが最高", "🥘", "#fecaca", "#fde68a", "2026-11-16"],
  ["b1", 252, "kenta", "バターチキンカレー", "スパイスから。タージ・マハルに行きたい", "🍛", "#fed7aa", "#fde047", "2026-11-20"],
  ["b1", 252, "demo", "チャパティ", "カレーに合わせて焼いてみた", "🫓", "#fef3c7", "#d6d3d1", "2026-11-21"],
  ["b1", 449, "misaki", "焼き餃子", "皮から手作り。50 個包んだ", "🥟", "#fef3c7", "#fdba74", "2026-11-24"],
  ["b1", 274, "yuto", "ロモ・サルタード", "ペルーの牛肉炒め。ポテトと一緒に", "🥩", "#fecaca", "#fcd34d", "2026-11-28"],
  ["b1", 86, "demo", "コシャリ", "エジプトの国民食。豆とパスタとご飯！", "🍲", "#fde68a", "#fdba74", "2026-12-03"],
  ["b1", 668, "misaki", "フィッシュ・アモック", "ココナッツミルクの蒸し料理", "🐟", "#bbf7d0", "#fef08a", "2026-12-07"],
  ["b1", 1018, "kenta", "ドネルケバブ", "エフェソスの遺跡を見ながら食べたい", "🥙", "#fed7aa", "#fecaca", "2026-12-11"],
  ["b2", 1, "aoi", "セビーチェ", "エクアドル風。トマト入り", "🐟", "#bae6fd", "#bbf7d0", "2026-11-30"],
  ["b2", 174, "misaki", "ビステッカ", "フィレンツェ風の厚切りステーキ", "🥩", "#fecaca", "#fde68a", "2026-12-08"],
];

export function createSeed(): MockState {
  const posts: Post[] = SEED_POSTS.map(([brigadeId, siteId, authorId, dishName, memo, emoji, from, to, date], i) => ({
    id: `p${i + 1}`,
    brigadeId,
    siteId,
    authorId,
    dishName,
    memo,
    recipe: "",
    refUrl: "",
    photos: [placeholderPhoto(emoji, from, to)],
    createdAt: day(date),
    updatedAt: day(date),
  }));

  return {
    currentUserId: null,
    users: [
      { id: "demo", password: "demo1234", displayName: "たびびと", avatar: null },
      { id: "kenta", password: "kenta1234", displayName: "けんた", avatar: null },
      { id: "misaki", password: "misaki1234", displayName: "みさき", avatar: null },
      { id: "yuto", password: "yuto1234", displayName: "ゆうと", avatar: null },
      { id: "aoi", password: "aoi1234", displayName: "あおい", avatar: null },
    ],
    brigades: [
      {
        id: "b1",
        name: "世界ごはん旅団",
        leaderId: "demo",
        memberIds: ["demo", "kenta", "misaki", "yuto"],
        topic: { siteId: 1110, setBy: "kenta", setAt: day("2026-12-12") },
        invites: [],
        createdAt: day("2026-11-01"),
      },
      {
        id: "b2",
        name: "ジャズと料理の会",
        leaderId: "misaki",
        memberIds: ["misaki", "demo", "aoi"],
        topic: null,
        invites: [],
        createdAt: day("2026-11-25"),
      },
    ],
    posts,
  };
}
