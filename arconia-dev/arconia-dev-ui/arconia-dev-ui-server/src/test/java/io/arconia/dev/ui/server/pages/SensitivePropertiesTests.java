package io.arconia.dev.ui.server.pages;

import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.actuate.endpoint.SanitizingFunction;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Unit tests for {@link SensitiveProperties}.
 */
class SensitivePropertiesTests {

    private final SensitiveProperties sensitiveProperties = new SensitiveProperties(List.of());

    @ParameterizedTest
    @ValueSource(strings = { "spring.datasource.password", "SPRING_DATASOURCE_PASSWORD", "app.client-secret", "AWS_SECRET_ACCESS_KEY",
            "github.token", "arconia.docling.bearer-token", "aws.credentials.value", "openai.api-key", "openai.apiKey", "OPENAI_API_KEY",
            "jwt.signing-key", "sun.java.command", "spring.application.json", "vcap.services.db.name",
            "arconia.otel.exporter.otlp.headers.Authorization", "arconia.openfeature.unleash.headers.authorization",
            "OTEL_EXPORTER_OTLP_HEADERS", "OTEL_EXPORTER_OTLP_TRACES_HEADERS", "otel.exporter.otlp.headers" })
    void propertyThatIsLikelyToHoldSecretIsSensitive(String name) {
        assertThat(this.sensitiveProperties.isSensitive(null, name, "value")).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "server.port", "spring.application.name", "spring.datasource.url", "spring.ai.ollama.base-url",
            "spring.cache.redis.key-prefix", "spring.ssl.bundle.jks.web.keystore.location", "user.home", "PATH" })
    void anyOtherPropertyIsNot(String name) {
        assertThat(this.sensitiveProperties.isSensitive(null, name, "value")).isFalse();
    }

    @ParameterizedTest
    @ValueSource(strings = { "postgresql://app:s3cret@localhost:5432/catalog", "jdbc:postgresql://app:s3cret@localhost/catalog",
            "https://user:token@example.com/repository.git", "redis://:s3cret@localhost:6379", "mongodb://app:s3/cret@localhost/catalog",
            "jdbc:postgresql://localhost:5432/catalog?user=app&password=s3cret",
            "jdbc:sqlserver://localhost:1433;databaseName=catalog;user=sa;password=s3cret", "jdbc:h2:mem:catalog;PWD=s3cret",
            "jdbc:sqlserver://localhost;trustStore=/certs/ca.jks;trustStorePassword=s3cret",
            "jdbc:mysql://(host=localhost,port=3306,user=app,password=s3cret)/catalog",
            "jdbc:mysql://address=(host=localhost)(port=3306)(user=app)(password=s3cret)/catalog",
            "jdbc:oracle:thin:app/s3cret@localhost:1521/XEPDB1", "jdbc:oracle:thin:app/s3@cret@//localhost:1521/catalog" })
    void valueThatIsUrlWithCredentialsIsSensitiveWhateverThePropertyIsNamed(String value) {
        assertThat(this.sensitiveProperties.isSensitive(null, "app.location", value)).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = { "jdbc:postgresql://localhost:5432/catalog", "http://localhost:11434", "mailto:someone@example.com",
            "jdbc:postgresql://localhost:5432/catalog?user=app@local&ssl=true", "jdbc:mysql://one:3306,two:3306/catalog?user=app@local",
            "jdbc:postgresql://localhost/catalog?search=a:b@c", "jdbc:postgresql://localhost/catalog?sslkey=/certs/key.pk8",
            "jdbc:oracle:thin:@localhost:1521/catalog", "jdbc:oracle:thin:@//localhost:1521/catalog",
            "jdbc:sqlserver://localhost:1433;user=app@example.com" })
    void valueThatIsUrlWithoutCredentialsIsNot(String value) {
        assertThat(this.sensitiveProperties.isSensitive(null, "spring.datasource.url", value)).isFalse();
    }

    @Test
    void sanitizingFunctionsOfTheApplicationDecideToo() {
        SensitiveProperties withApplicationRule = new SensitiveProperties(
                List.of(SanitizingFunction.sanitizeValue().ifKeyEquals("app.customer-number")));

        assertThat(withApplicationRule.isSensitive(null, "app.customer-number", "12345")).isTrue();
        assertThat(withApplicationRule.isSensitive(null, "spring.datasource.password", "s3cret")).isTrue();
        assertThat(withApplicationRule.isSensitive(null, "server.port", "8080")).isFalse();
    }

}
