# テストの方針

[development-plan.md](development-plan.md) の Phase 6 で決めた、テストの書き方と置き場所。層ごとにサンプルがあり、PR ごとに CI（GitHub Actions）で動く。

| 層 | ツール | 置き場所 | いま入っているサンプル |
|---|---|---|---|
| バックエンド（結合） | JUnit 5、Spring Boot Test、MockMvc、Testcontainers（PostgreSQL 18） | `backend/src/test/java/` | `HealthApiTest`（死活）、`SecurityFoundationTest`（401・403・404・500、CSRF）、`SchemaTest`（DB の制約、キック、スタンプ） |
| API 契約（OpenAPI との一致） | json-schema-validator（バックエンドのテストの中）、Redocly CLI（定義の検査） | `OpenApiContract`、`redocly.yaml` | エラーの形が OpenAPI の `Problem` に合うか、エラーコードの一覧が同じか |
| フロント（単体） | Vitest、React Testing Library | `frontend/src/**/*.test.ts(x)` | `SiteName.test.tsx`（部品）、`api.test.ts`（API の呼び出し、CSRF） |
| E2E | Playwright（スマホの画面）、本物のバックエンド・DB・S3（docker compose の `e2e` プロファイル） | `frontend/e2e/` | `auth.spec.ts`（登録・ログイン・表示名）、`two-users.spec.ts`（招待 → お題 → 写真つき投稿 → スタンプとお題クリア → 団長が削除）、`permissions.spec.ts`（旅団の外の人、団員の権限を API でも確かめる）、`guest.spec.ts`（ゲストで見本の旅団を見る。できない操作） |

> 結合テスト：画面からは呼ばず、API を実際に呼んで、DB まで通して確かめるテスト。
> Testcontainers：テストのたびに、Docker で本物の PostgreSQL を起動してくれる道具。
> 契約テスト：API の実際の応答が、設計（OpenAPI）に書いた形と合っているかを確かめるテスト。
> E2E（End to End）：ブラウザを自動で動かして、画面の操作を最初から最後まで確かめるテスト。

## 方針

- **権限のテストと主な流れを優先する**。カバレッジの数値の目標は置かない。
- API を作る PR（Phase 7）には、[api-design.md](api-design.md) の 3 章（権限表との対応）の条件ごとに、**許される場合と拒否される場合の両方**のテストを入れる。拒否は `401`・`403`・`404` を区別して確かめる。
- API のテストでは、応答が OpenAPI に合うかも確かめる（`OpenApiContract.assertConforms`）。
- テストデータは、**テストごとに必要なものだけを作る**。世界遺産と国は、マイグレーション（V2）で入っているものを使う。

## 動かし方

| 何を | コマンド |
|---|---|
| バックエンドの全テスト（Docker が必要） | `cd backend && ./gradlew test` |
| 1 つのテストだけ | `cd backend && ./gradlew test --tests '*SchemaTest'` |
| フロントの単体テスト | `cd frontend && npm test` |
| OpenAPI の検査 | `cd frontend && npm run lint:api` |
| OpenAPI から型を作り直す（定義を変えたら必ず） | `cd frontend && npm run gen:api` |
| E2E | `cd frontend && npm run build && npm run e2e`（初回だけ `npx playwright install chromium`）。バックエンドは Playwright が `docker compose --profile e2e up --build` で起動する。終わったら `docker compose --profile e2e down` |

## バックエンド

### 結合テストの書き方

```java
@IntegrationTest            // DB（Testcontainers）と MockMvc を使う共通設定
class SampleTest {

    @Autowired TestData data;   // テストデータを SQL で作る
    @Autowired MockMvc mvc;

    @BeforeEach
    void clean() { data.clean(); }   // 世界遺産と国以外の全データを消す

    @Test
    void 例() throws Exception {
        UUID demo = data.user("demo");
        UUID kenta = data.user("kenta");
        UUID brigade = data.brigade(demo);         // demo が団長
        data.member(brigade, kenta);               // kenta は団員
        data.post(brigade, kenta, TestData.MACAO, "エッグタルト");
        // mvc.perform(...) で API を呼び、応答と DB の状態を確かめる
    }
}
```

- `IntegrationTest`（`com.culitage.support`）：`@SpringBootTest`、`@AutoConfigureMockMvc`、Testcontainers の設定をまとめた注釈。PostgreSQL のコンテナは、テストの実行全体で 1 つを使い回す。
- `TestData`：ユーザー、旅団、団員、お題、投稿、写真、招待リンクを SQL で作る。API に依存しないので、まだ作っていない機能のテストデータも作れる。遺産の番号は `TestData.KYOTO`（古都京都）、`MACAO`（マカオ歴史地区）、`ANGKOR`（アンコール）。

### 権限のテスト

`TestAuth`（`com.culitage.support`）で、「その人としてログイン済み」のリクエストを作る。ログインの API を通さずに、セッションの認証だけを作るので速い。状態を変える API のために、CSRF トークンも付く。

```java
import static com.culitage.support.TestAuth.as;

// 団員がキックしようとすると 403、団長なら 204、旅団の外の人は 404、未ログインは 401
mvc.perform(delete(URL, brigade, target).with(as(member))).andExpect(status().isForbidden());
mvc.perform(delete(URL, brigade, target).with(as(leader))).andExpect(status().isNoContent());
mvc.perform(delete(URL, brigade, target).with(as(outsider))).andExpect(status().isNotFound());
mvc.perform(delete(URL, brigade, target)).andExpect(status().isUnauthorized());
```

CSRF の拒否を確かめるときは `asWithoutCsrf` を使う（`SecurityFoundationTest` が見本）。

### 契約テスト

```java
MvcResult r = mvc.perform(get("/api/brigades/{id}", brigade).with(as(demo))).andReturn();
OpenApiContract.assertConforms(r, "get", "/brigades/{brigadeId}");  // パスは OpenAPI の書き方（/api は付けない）
```

ステータスコードが OpenAPI にあること、本文がスキーマ（型、必須の項目、enum、null にしてよいか）に合うことを確かめる。

## フロント

- 部品のテストは、部品のファイルの隣に `*.test.tsx` を置く（`src/components/SiteName.test.tsx` が見本）。
- API を呼ぶ処理のテストは、`fetch` を差し替えて確かめる（`src/lib/api.test.ts` が見本）。
- API の型は `src/api/schema.d.ts`（OpenAPI から自動で作る。手で書き換えない）。CI は、OpenAPI と型がずれていないかを確かめる。

## E2E の書き方

- テストはそれぞれ新しいユーザーと旅団で動く（`uniqueLoginId`）ので、並べて動かしても干渉しない
- 2 人のやり取りは、Cookie を共有しない 2 つの画面（`newUserPage`）で確かめる
- Next.js は前に開いた画面を隠して残すので、要素は `visible(...)` で見えているものに絞る
- 写真は、ブラウザで読める本物の PNG をテストの中で作って選ぶ（`photo()`）
- 権限は、画面のボタンの出し分けだけでなく、API を直接呼んでも断られることを確かめる（`page.request`）

## CI（GitHub Actions）

PR で、変更のあった側だけが動く。

| ワークフロー | 動くとき | すること |
|---|---|---|
| `ci-backend.yml` | `backend/` か `docs/api/` を変えたとき | ビルドと全テスト、Docker イメージのビルド |
| `ci-frontend.yml` | `frontend/` か `docs/api/` を変えたとき | lint、OpenAPI の検査、型のずれの確認、単体テスト、ビルド、Docker イメージのビルド |
| `ci-e2e.yml` | `frontend/`、`backend/`、`docker-compose.yml` を変えたとき | E2E（本物のバックエンドを docker compose で起動する） |

Dependabot が、毎週月曜に、依存関係・GitHub Actions・Docker イメージの更新を PR にする（`.github/dependabot.yml`）。
