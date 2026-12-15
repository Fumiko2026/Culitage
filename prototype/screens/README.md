# 画面のプロトタイプ（Phase 4）

世界遺産ごはん旅団の画面の試作。データはブラウザの localStorage に置き、バックエンドにはつながない（作り捨て）。
結果と見方は [docs/prototype-results.md](../../docs/prototype-results.md) の「画面のプロトタイプの結果」。

```
npm install
npm run dev -- --port 3100
```

http://localhost:3100 で、ユーザー ID `demo`、パスワード `demo1234` でログインする。

- 世界遺産のデータ（`public/data/sites.json`）：`prototype/data/world-heritage-sites.json` を 1 行にしたもの（Wikidata、CC0）
- 国境（`public/data/countries-*.geojson`）：Natural Earth（パブリックドメイン）の 50m の国境を、mapshaper で 5%／10%／20% に簡単にしたもの
