package com.culitage.support;

import com.culitage.TestcontainersConfiguration;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;

/**
 * DB（Testcontainers の PostgreSQL）と MockMvc を使う結合テストの共通設定。
 *
 * <p>テストデータは {@link TestData} で作る。テストの前に {@code data.clean()} で、世界遺産と国以外の全データを消す。
 */
@Target(ElementType.TYPE)
@Retention(RetentionPolicy.RUNTIME)
@Documented
@SpringBootTest
@AutoConfigureMockMvc
@Import({TestcontainersConfiguration.class, TestData.class})
public @interface IntegrationTest {
}
