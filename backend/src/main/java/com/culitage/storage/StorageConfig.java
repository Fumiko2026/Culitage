package com.culitage.storage;

import java.net.URI;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import software.amazon.awssdk.auth.credentials.AwsBasicCredentials;
import software.amazon.awssdk.auth.credentials.AwsCredentialsProvider;
import software.amazon.awssdk.auth.credentials.DefaultCredentialsProvider;
import software.amazon.awssdk.auth.credentials.StaticCredentialsProvider;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.S3Configuration;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.S3Exception;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;

/**
 * S3 のクライアント。サーバーからの接続（{@code endpoint}）と、ブラウザ向けの署名付き URL（{@code publicEndpoint}）で、
 * 接続先を分ける（docker compose の中では、サーバーから見た名前とブラウザから見た名前が違うため）。
 */
@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(StorageProperties.class)
class StorageConfig {

    private static final Logger log = LoggerFactory.getLogger(StorageConfig.class);

    @Bean
    AwsCredentialsProvider awsCredentialsProvider(StorageProperties props) {
        if (StorageProperties.blank(props.accessKey())) {
            return DefaultCredentialsProvider.builder().build();
        }
        return StaticCredentialsProvider.create(AwsBasicCredentials.create(props.accessKey(), props.secretKey()));
    }

    @Bean(destroyMethod = "close")
    S3Client s3Client(StorageProperties props, AwsCredentialsProvider credentials) {
        var builder = S3Client.builder().region(Region.of(props.region())).credentialsProvider(credentials)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(props.pathStyle()).build());
        if (!StorageProperties.blank(props.endpoint())) {
            builder.endpointOverride(URI.create(props.endpoint()));
        }
        S3Client client = builder.build();
        if (props.createBucket()) {
            createBucketIfMissing(client, props.bucket());
        }
        return client;
    }

    @Bean(destroyMethod = "close")
    S3Presigner s3Presigner(StorageProperties props, AwsCredentialsProvider credentials) {
        var builder = S3Presigner.builder().region(Region.of(props.region())).credentialsProvider(credentials)
                .serviceConfiguration(S3Configuration.builder().pathStyleAccessEnabled(props.pathStyle()).build());
        if (!StorageProperties.blank(props.publicEndpoint())) {
            builder.endpointOverride(URI.create(props.publicEndpoint()));
        }
        return builder.build();
    }

    private static void createBucketIfMissing(S3Client client, String bucket) {
        try {
            client.headBucket(r -> r.bucket(bucket));
        } catch (NoSuchBucketException e) {
            client.createBucket(r -> r.bucket(bucket));
            log.info("バケットを作成しました: {}", bucket);
        } catch (S3Exception e) {
            if (e.statusCode() != 404) {
                throw e;
            }
            client.createBucket(r -> r.bucket(bucket));
            log.info("バケットを作成しました: {}", bucket);
        }
    }
}
