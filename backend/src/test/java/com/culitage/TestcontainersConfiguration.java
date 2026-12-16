package com.culitage;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.springframework.test.context.DynamicPropertyRegistrar;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * テスト用の PostgreSQL と S3（RustFS）。コンテナは、テストの実行全体で 1 つずつを使い回す。
 *
 * <ul>
 *   <li>PostgreSQL：本番と同じ主要バージョン（18）
 *   <li>S3：docker-compose.yml と同じ RustFS。バケットは、起動時にアプリが作る（{@code app.s3.create-bucket}）
 * </ul>
 */
@TestConfiguration(proxyBeanMethods = false)
public class TestcontainersConfiguration {

    static final String S3_ACCESS_KEY = "test-access";
    static final String S3_SECRET_KEY = "test-secret-key";

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgresContainer() {
        return new PostgreSQLContainer("postgres:18")
                .withEnv("POSTGRES_INITDB_ARGS", "--encoding=UTF8 --locale=en_US.utf8");
    }

    @Bean
    GenericContainer<?> s3Container() {
        return new GenericContainer<>("rustfs/rustfs:1.0.7")
                .withEnv("RUSTFS_ACCESS_KEY", S3_ACCESS_KEY)
                .withEnv("RUSTFS_SECRET_KEY", S3_SECRET_KEY)
                .withExposedPorts(9000)
                .waitingFor(Wait.forListeningPort());
    }

    @Bean
    DynamicPropertyRegistrar s3Properties(GenericContainer<?> s3Container) {
        return registry -> {
            String endpoint = "http://" + s3Container.getHost() + ":" + s3Container.getMappedPort(9000);
            registry.add("app.s3.endpoint", () -> endpoint);
            registry.add("app.s3.public-endpoint", () -> endpoint);
            registry.add("app.s3.access-key", () -> S3_ACCESS_KEY);
            registry.add("app.s3.secret-key", () -> S3_SECRET_KEY);
            registry.add("app.s3.bucket", () -> "culitage-test");
            // RustFS の既定のリージョン（ほかのリージョンだと、バケットの作成が断られる）
            registry.add("app.s3.region", () -> "us-east-1");
            registry.add("app.s3.create-bucket", () -> "true");
        };
    }
}
