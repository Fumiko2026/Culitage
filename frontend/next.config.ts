import type { NextConfig } from "next";

// バックエンド（Spring Boot）の URL。開発では /api を、ここへ転送する（rewrites はビルド時に決まる）。
// 本番は ALB が /api を Spring Boot へ振り分けるので、この転送は使われない
const backendUrl = process.env.BACKEND_URL ?? "http://localhost:8080";

const nextConfig: NextConfig = {
  // Docker イメージを小さくするため、実行に必要なファイルだけを出力する
  output: "standalone",
  cacheComponents: true,
  partialPrefetching: true,
  // 画面のセキュリティヘッダー。API の応答には、Spring Security が付ける
  async headers() {
    return [
      {
        source: "/:path*",
        headers: [
          // ほかのサイトの iframe に埋め込ませない（クリックジャッキング対策）。X-Frame-Options は古いブラウザ向け
          { key: "Content-Security-Policy", value: "frame-ancestors 'none'" },
          { key: "X-Frame-Options", value: "DENY" },
          // Content-Type を推測させない
          { key: "X-Content-Type-Options", value: "nosniff" },
          // ほかのサイトへは、オリジン（https://ドメイン）だけを渡す。招待リンクの ID などのパスは渡さない。
          // no-referrer にはしない：OpenStreetMap のタイルは Referer が必要（docs/prototype-results.md の 3 章）
          { key: "Referrer-Policy", value: "strict-origin-when-cross-origin" },
          // HTTPS だけで使わせる（http の localhost では、ブラウザが無視する）
          { key: "Strict-Transport-Security", value: "max-age=31536000" },
        ],
      },
    ];
  },
  // ブラウザからは同一オリジンの /api に見せる（CORS が要らない。docs/api-design.md の 1.2 節）
  async rewrites() {
    return [{ source: "/api/:path*", destination: `${backendUrl}/api/:path*` }];
  },
  // Tailwind CSS（Turbopack 用ローダー）
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
      },
    },
  },
};

export default nextConfig;
