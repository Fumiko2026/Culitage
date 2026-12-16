package com.culitage.support;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.fail;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.ObjectNode;
import tools.jackson.dataformat.yaml.YAMLMapper;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 契約テスト：実際のレスポンスが、OpenAPI（docs/api/openapi.yaml）の定義に合っているかを確かめる。
 *
 * <pre>{@code
 * MvcResult r = mvc.perform(get("/api/me").with(as(alice))).andReturn();
 * OpenApiContract.assertConforms(r, "get", "/me");   // パスは OpenAPI の書き方（servers の /api は除く）
 * }</pre>
 *
 * <p>ステータスコードが定義にあること、本文が定義のスキーマ（型、必須項目、enum、null の可否）に合うことを見る。
 * OpenAPI 3.1 のスキーマは JSON Schema 2020-12 なので、そのまま検証できる。
 */
public final class OpenApiContract {

    private static final ObjectMapper JSON = JsonMapper.builder().build();
    private static final SchemaRegistry SCHEMAS = SchemaRegistry.withDefaultDialect(SpecificationVersion.DRAFT_2020_12);
    private static final JsonNode DOC = load();

    private OpenApiContract() {
    }

    private static JsonNode load() {
        // テストは backend/ を作業ディレクトリにして動く（Gradle）
        Path path = Path.of("..", "docs", "api", "openapi.yaml");
        try {
            return YAMLMapper.builder().build().readTree(Files.readString(path));
        } catch (IOException e) {
            throw new IllegalStateException("OpenAPI の定義を読めません: " + path.toAbsolutePath(), e);
        }
    }

    /** OpenAPI の定義の全体。 */
    public static JsonNode document() {
        return DOC;
    }

    /**
     * レスポンスのステータスと本文が、{@code method}（get、post など）と {@code path}（例: {@code /brigades/{brigadeId}}）の
     * 定義に合っていることを確かめる。
     */
    public static void assertConforms(MvcResult result, String method, String path) throws IOException {
        int status = result.getResponse().getStatus();
        JsonNode operation = DOC.path("paths").path(path).path(method.toLowerCase());
        if (operation.isMissingNode()) {
            fail("OpenAPI に %s %s の定義がありません", method.toUpperCase(), path);
        }
        JsonNode response = resolve(operation.path("responses").path(String.valueOf(status)));
        if (response.isMissingNode()) {
            fail("OpenAPI の %s %s に、ステータス %d のレスポンスが定義されていません。実際の本文: %s", method.toUpperCase(), path,
                    status, result.getResponse().getContentAsString());
        }
        JsonNode content = response.path("content");
        String body = result.getResponse().getContentAsString();
        if (content.isMissingNode()) {
            assertThat(body).as("本文なしと定義されたレスポンスに、本文がある").isEmpty();
            return;
        }
        String contentType = result.getResponse().getContentType();
        String mediaType = contentType == null ? "" : contentType.split(";")[0].trim();
        JsonNode media = content.path(mediaType);
        if (media.isMissingNode()) {
            fail("OpenAPI の %s %s（%d）に、Content-Type %s が定義されていません（定義: %s）", method.toUpperCase(), path, status,
                    mediaType, content.propertyNames());
        }
        validate(media.path("schema"), body);
    }

    /** {@code components/schemas} のスキーマ {@code schemaName} に、JSON {@code body} が合うことを確かめる。 */
    public static void assertSchema(String schemaName, String body) throws IOException {
        ObjectNode ref = JSON.createObjectNode().put("$ref", "#/components/schemas/" + schemaName);
        validate(ref, body);
    }

    private static void validate(JsonNode schema, String body) throws IOException {
        // スキーマの中の $ref（#/components/...）が解決できるように、components を同じ文書に入れる
        ObjectNode root = (ObjectNode) schema.deepCopy();
        root.set("components", DOC.get("components"));
        Schema compiled = SCHEMAS.getSchema(JSON.writeValueAsString(root));
        List<Error> errors = compiled.validate(JSON.readTree(body));
        assertThat(errors).as("レスポンスが OpenAPI のスキーマに合わない。本文: %s", body).isEmpty();
    }

    private static JsonNode resolve(JsonNode node) {
        JsonNode ref = node.get("$ref");
        return ref == null ? node : DOC.at(ref.asString().substring(1));
    }
}
