package com.culitage.storage;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * ファイルの保存先（S3）の設定。{@code app.s3.*}（application.properties）。
 *
 * @param endpoint サーバーから S3 への接続先。空なら Amazon S3
 * @param publicEndpoint ブラウザから S3 への接続先（署名付き URL に入る）。空なら Amazon S3
 * @param pathStyle バケットをパスに入れるか（RustFS など S3 互換のストレージ）
 * @param accessKey 空なら、既定の方法（ECS のタスクロールなど）で認証情報を得る
 * @param createBucket 起動時にバケットが無ければ作る（テスト用。本番では使わない）
 */
@ConfigurationProperties("app.s3")
public record StorageProperties(
        String bucket, String region, String endpoint, String publicEndpoint, boolean pathStyle, String accessKey,
        String secretKey, boolean createBucket) {

    static boolean blank(String s) {
        return s == null || s.isBlank();
    }
}
