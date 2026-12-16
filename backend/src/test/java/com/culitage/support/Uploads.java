package com.culitage.support;

import static com.culitage.support.TestAuth.as;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.jayway.jsonpath.JsonPath;
import java.io.ByteArrayOutputStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

/**
 * 写真のアップロードを、ブラウザと同じ流れで行う（開始 → S3 へフォームで送る → 完了）。テストの S3 は RustFS。
 *
 * <pre>{@code
 * UUID photo = uploads.verified(mvc, demo, "post");   // 検証済みの料理の写真
 * }</pre>
 */
public final class Uploads {

    private static final HttpClient HTTP = HttpClient.newHttpClient();

    /** JPEG の先頭バイト（FF D8 FF）で始まる、テスト用のデータ */
    public static final byte[] JPEG = image(new int[] {0xFF, 0xD8, 0xFF, 0xE0}, 256);
    /** PNG の先頭バイトで始まる、テスト用のデータ */
    public static final byte[] PNG = image(new int[] {0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A}, 128);

    private Uploads() {
    }

    static byte[] image(int[] magic, int size) {
        byte[] b = new byte[size];
        for (int i = 0; i < magic.length; i++) {
            b[i] = (byte) magic[i];
        }
        return b;
    }

    public record Started(UUID photoId, String url, Map<String, String> fields, MvcResult result) {
    }

    public static Started start(MockMvc mvc, UUID user, String purpose, String contentType, long size) throws Exception {
        MvcResult r = mvc.perform(post("/api/uploads").contentType(MediaType.APPLICATION_JSON)
                        .content("{\"purpose\":\"%s\",\"contentType\":\"%s\",\"sizeBytes\":%d}".formatted(purpose, contentType, size))
                        .with(as(user)))
                .andExpect(status().isCreated()).andReturn();
        String json = r.getResponse().getContentAsString();
        return new Started(UUID.fromString(JsonPath.read(json, "$.photoId")), JsonPath.read(json, "$.url"),
                new LinkedHashMap<>(JsonPath.<Map<String, String>>read(json, "$.fields")), r);
    }

    /** ブラウザと同じく、フォーム（multipart/form-data）で S3 へ送る。ファイルは最後の項目。S3 の応答のステータスを返す */
    public static int toS3(Started s, String contentType, byte[] file) throws Exception {
        String boundary = "----culitage" + UUID.randomUUID();
        ByteArrayOutputStream body = new ByteArrayOutputStream();
        for (Map.Entry<String, String> f : s.fields().entrySet()) {
            body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"" + f.getKey() + "\"\r\n\r\n"
                    + f.getValue() + "\r\n").getBytes(StandardCharsets.UTF_8));
        }
        body.write(("--" + boundary + "\r\nContent-Disposition: form-data; name=\"file\"; filename=\"x\"\r\n"
                + "Content-Type: " + contentType + "\r\n\r\n").getBytes(StandardCharsets.UTF_8));
        body.write(file);
        body.write(("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8));
        return HTTP.send(HttpRequest.newBuilder(URI.create(s.url()))
                        .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                        .POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray())).build(),
                HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    /** 開始・S3 へ送る・完了まで。検証済みの写真の ID を返す */
    public static UUID verified(MockMvc mvc, UUID user, String purpose) throws Exception {
        Started s = start(mvc, user, purpose, "image/jpeg", JPEG.length);
        assertThat(toS3(s, "image/jpeg", JPEG)).isBetween(200, 204);
        mvc.perform(post("/api/uploads/{id}/complete", s.photoId()).with(as(user))).andExpect(status().isOk());
        return s.photoId();
    }

    /** 署名付き URL から、ファイルを取ってくる（ステータスを返す） */
    public static int fetch(String url) throws Exception {
        return HTTP.send(HttpRequest.newBuilder(URI.create(url)).GET().build(), HttpResponse.BodyHandlers.discarding())
                .statusCode();
    }
}
