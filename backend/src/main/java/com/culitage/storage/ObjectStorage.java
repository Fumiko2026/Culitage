package com.culitage.storage;

import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.security.InvalidKeyException;
import java.security.NoSuchAlgorithmException;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Base64;
import java.util.Collection;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.auth.credentials.AwsCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.AwsSessionCredentials;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;
import software.amazon.awssdk.services.s3.model.NoSuchKeyException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * S3 のファイルの操作（docs/api-design.md の 4 章）。ファイル本体はブラウザと S3 の間を直接流れ、サーバーは通さない。
 *
 * <ul>
 *   <li>アップロード：署名付き POST（キー・Content-Type・サイズを条件に入れる）
 *   <li>検証：サイズの確認と、先頭バイトの読み取り
 *   <li>取得：署名付き GET
 * </ul>
 */
@Component
public class ObjectStorage {

    /** 署名付き POST。{@code fields} はフォームにそのまま入れ、ファイル本体は最後の項目 {@code file} で送る。 */
    public record PostForm(String url, Map<String, String> fields, Instant expiresAt) {
    }

    private static final Logger log = LoggerFactory.getLogger(ObjectStorage.class);
    private static final DateTimeFormatter AMZ_DATE = DateTimeFormatter.ofPattern("yyyyMMdd'T'HHmmss'Z'")
            .withZone(ZoneOffset.UTC);

    private final StorageProperties props;
    private final S3Client s3;
    private final S3Presigner presigner;
    private final AwsCredentialsProvider credentials;

    ObjectStorage(StorageProperties props, S3Client s3, S3Presigner presigner, AwsCredentialsProvider credentials) {
        this.props = props;
        this.s3 = s3;
        this.presigner = presigner;
        this.credentials = credentials;
    }

    /**
     * 署名付き POST（AWS Signature Version 4 の POST ポリシー）を作る。AWS SDK には POST 用の署名がないので、自分で作る。
     * 条件は、バケット、キー（完全一致）、Content-Type（完全一致）、サイズ（{@code sizeBytes} ちょうど）、有効期限。
     */
    public PostForm presignPost(String key, String contentType, long sizeBytes, Duration ttl) {
        AwsCredentials c = credentials.resolveCredentials();
        Instant now = Instant.now();
        Instant expires = now.plus(ttl);
        String amzDate = AMZ_DATE.format(now);
        String date = amzDate.substring(0, 8);
        String credential = c.accessKeyId() + "/" + date + "/" + props.region() + "/s3/aws4_request";
        String token = c instanceof AwsSessionCredentials session ? session.sessionToken() : null;

        StringBuilder conditions = new StringBuilder()
                .append("{\"bucket\":").append(json(props.bucket())).append("},")
                .append("[\"eq\",\"$key\",").append(json(key)).append("],")
                .append("[\"eq\",\"$Content-Type\",").append(json(contentType)).append("],")
                .append("[\"content-length-range\",").append(sizeBytes).append(',').append(sizeBytes).append("],")
                .append("{\"x-amz-algorithm\":\"AWS4-HMAC-SHA256\"},")
                .append("{\"x-amz-credential\":").append(json(credential)).append("},")
                .append("{\"x-amz-date\":\"").append(amzDate).append("\"}");
        if (token != null) {
            conditions.append(",{\"x-amz-security-token\":").append(json(token)).append('}');
        }
        String policy = "{\"expiration\":\"" + DateTimeFormatter.ISO_INSTANT.format(expires.truncatedTo(java.time.temporal.ChronoUnit.SECONDS))
                + "\",\"conditions\":[" + conditions + "]}";
        String policyB64 = Base64.getEncoder().encodeToString(policy.getBytes(StandardCharsets.UTF_8));

        byte[] signingKey = hmac(("AWS4" + c.secretAccessKey()).getBytes(StandardCharsets.UTF_8), date);
        signingKey = hmac(signingKey, props.region());
        signingKey = hmac(signingKey, "s3");
        signingKey = hmac(signingKey, "aws4_request");
        String signature = HexFormat.of().formatHex(hmac(signingKey, policyB64));

        Map<String, String> fields = new LinkedHashMap<>();
        fields.put("key", key);
        fields.put("Content-Type", contentType);
        fields.put("x-amz-algorithm", "AWS4-HMAC-SHA256");
        fields.put("x-amz-credential", credential);
        fields.put("x-amz-date", amzDate);
        if (token != null) {
            fields.put("x-amz-security-token", token);
        }
        fields.put("policy", policyB64);
        fields.put("x-amz-signature", signature);
        return new PostForm(postUrl(), fields, expires);
    }

    /** 署名付き GET の URL。{@code contentType} を指定すると、応答の Content-Type として固定する（検証済みの形式）。 */
    public URI presignGet(String key, String contentType, Duration ttl) {
        return URI.create(presigner.presignGetObject(r -> r.signatureDuration(ttl)
                .getObjectRequest(g -> {
                    g.bucket(props.bucket()).key(key);
                    if (contentType != null) {
                        g.responseContentType(contentType);
                    }
                }))
                .url().toString());
    }

    /** サーバーが持つファイルを置く（ゲストの見本の絵だけ。利用者の写真は、署名付き POST で直接送る）。 */
    public void put(String key, String contentType, byte[] body) {
        s3.putObject(r -> r.bucket(props.bucket()).key(key).contentType(contentType),
                software.amazon.awssdk.core.sync.RequestBody.fromBytes(body));
    }

    /** ファイルのサイズ。無ければ空。 */
    public Optional<Long> size(String key) {
        try {
            return Optional.of(s3.headObject(r -> r.bucket(props.bucket()).key(key)).contentLength());
        } catch (NoSuchKeyException e) {
            return Optional.empty();
        } catch (S3Exception e) {
            if (e.statusCode() == 404) {
                return Optional.empty();
            }
            throw e;
        }
    }

    /** 先頭の {@code n} バイト（ファイルが短ければ、その分だけ）。 */
    public byte[] head(String key, int n) {
        ResponseBytes<GetObjectResponse> bytes = s3.getObjectAsBytes(
                r -> r.bucket(props.bucket()).key(key).range("bytes=0-" + (n - 1)));
        return bytes.asByteArray();
    }

    /** 消す。失敗はログに残すだけ（データの整合は DB が正。残ったファイルは掃除で消える）。 */
    public void delete(String key) {
        try {
            s3.deleteObject(r -> r.bucket(props.bucket()).key(key));
        } catch (RuntimeException e) {
            log.warn("S3 のファイルを消せませんでした: {}", key, e);
        }
    }

    public void deleteAll(Collection<String> keys) {
        keys.forEach(this::delete);
    }

    private String postUrl() {
        if (StorageProperties.blank(props.publicEndpoint())) {
            return "https://" + props.bucket() + ".s3." + props.region() + ".amazonaws.com/";
        }
        String base = props.publicEndpoint().replaceAll("/+$", "");
        return props.pathStyle() ? base + "/" + props.bucket() : base;
    }

    private static byte[] hmac(byte[] key, String data) {
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(key, "HmacSHA256"));
            return mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException | InvalidKeyException e) {
            throw new IllegalStateException(e);
        }
    }

    /** JSON の文字列（ポリシーに入れる値。キーや Content-Type はサーバーが作るので、引用符と \ だけを逃がせばよい）。 */
    private static String json(String s) {
        return "\"" + s.replace("\\", "\\\\").replace("\"", "\\\"") + "\"";
    }
}
