// 試作（Phase 4）のデータの形。Phase 5 の DB・API 設計の入力にする。

export type Category = "cultural" | "natural" | "mixed";

export type SiteCountry = { iso2: string | null; iso3: string | null; name_en: string | null };

/** 世界遺産（Wikidata から作った JSON。prototype/data/world-heritage-sites.json） */
export type Site = {
  id: number; // ユネスコの登録番号
  wikidata: string;
  name_ja: string | null;
  name_en: string | null;
  lat: number | null;
  lon: number | null;
  countries: SiteCountry[];
  year: number | null;
  category: Category | null;
  wikipedia_ja: string | null;
  wikipedia_en: string | null;
  unesco_url: string;
};

/** 国（Natural Earth の国境データから。日本語名と大陸） */
export type Country = { iso3: string; nameJa: string; continent: string };

export type User = {
  id: string; // ユーザー ID（ログインに使う）
  password: string; // 試作なので平文。本番はハッシュ化する（NFR-02）
  displayName: string;
  avatar: string | null; // 画像（data URL）
};

export type Invite = {
  token: string;
  createdBy: string;
  createdAt: string;
  expiresAt: string; // 発行から 7 日（FR-TEAM-02）
  revoked: boolean;
};

export type Topic = { siteId: number; setBy: string; setAt: string };

export type Brigade = {
  id: string;
  name: string;
  leaderId: string;
  memberIds: string[];
  topic: Topic | null;
  invites: Invite[];
  createdAt: string;
};

export type Post = {
  id: string;
  brigadeId: string;
  siteId: number;
  authorId: string;
  dishName: string; // 必須
  memo: string;
  recipe: string; // 作り方（任意）
  refUrl: string; // 参考にしたレシピの URL（任意）
  photos: string[]; // 1〜4 枚（data URL）
  createdAt: string;
  updatedAt: string;
};

export type MockState = {
  users: User[];
  brigades: Brigade[];
  posts: Post[];
  currentUserId: string | null;
};
