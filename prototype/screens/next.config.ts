import type { NextConfig } from "next";

const nextConfig: NextConfig = {
  /* config options here */
  cacheComponents: true,
  partialPrefetching: true,
  // 試作の動作確認を、localhost とは別の保存領域（127.0.0.1）でも行えるようにする
  allowedDevOrigins: ["127.0.0.1"],
  // 試作は、データをブラウザ（localStorage）に置くので、すべての画面をブラウザだけで描く。
  // そのため、開発時の instant navigation の自動の検証は切る（本番のコードでは見直す）
  experimental: {
    instantInsights: {
      validationLevel: "manual-warning",
    },
  },
  turbopack: {
    rules: {
      "*.css": {
        loaders: ["@tailwindcss/turbopack"],
        as: "*.css",
      },
    },
  },
};

export default nextConfig;
