package com.authvane.spring.connector.config;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.URI;
import java.time.Duration;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;

class AuthvaneConnectorPropertiesTest {

    @Configuration(proxyBeanMethods = false)
    @EnableConfigurationProperties(AuthvaneConnectorProperties.class)
    static class TestConfig {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(TestConfig.class);

    @Test
    void defaultValuesArePopulatedWhenOnlyRequiredFieldsAreGiven() {
        runner.withPropertyValues(
                "authvane.connector.base-url=https://auth.example.com",
                "authvane.connector.app-slug=acme",
                "authvane.connector.client-id=client-1",
                "authvane.connector.client-secret=secret-1"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            AuthvaneConnectorProperties props = context.getBean(AuthvaneConnectorProperties.class);

            assertThat(props.enabled()).isTrue();
            assertThat(props.clockSkew()).isEqualTo(Duration.ofSeconds(60));
            assertThat(props.http().connectTimeout()).isEqualTo(Duration.ofSeconds(2));
            assertThat(props.http().readTimeout()).isEqualTo(Duration.ofSeconds(5));
            assertThat(props.permissionSync().enabled()).isTrue();
            assertThat(props.permissionSync().defaultGroup()).isEqualTo("General");
            assertThat(props.permissionSync().initialBackoff()).isEqualTo(Duration.ofSeconds(2));
            assertThat(props.permissionSync().maxBackoff()).isEqualTo(Duration.ofMinutes(5));
            assertThat(props.permissionCache().defaultMaxAge()).isEqualTo(Duration.ofSeconds(60));
            assertThat(props.permissionCache().staleIfError()).isEqualTo(Duration.ofMinutes(5));
            assertThat(props.permissionCache().maximumSize()).isEqualTo(10000L);
            assertThat(props.security().defaultFilterChain()).isTrue();
            assertThat(props.security().publicPaths()).isEmpty();
        });
    }

    @Test
    void derivedUrisWithTrailingSlashInBaseUrl() {
        runner.withPropertyValues(
                "authvane.connector.base-url=https://auth.example.com/",
                "authvane.connector.app-slug=acme",
                "authvane.connector.client-id=client-1",
                "authvane.connector.client-secret=secret-1"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            AuthvaneConnectorProperties props = context.getBean(AuthvaneConnectorProperties.class);

            assertThat(props.resolvedIssuerUri()).isEqualTo(URI.create("https://auth.example.com/acme"));
            assertThat(props.jwksUri()).isEqualTo(URI.create("https://auth.example.com/acme/.well-known/jwks.json"));
            assertThat(props.serviceApiUri()).isEqualTo(URI.create("https://auth.example.com/v1/acme/service"));
        });
    }

    @Test
    void customIssuerUriOverridesResolvedIssuerUri() {
        runner.withPropertyValues(
                "authvane.connector.base-url=https://auth.example.com/",
                "authvane.connector.issuer-uri=https://public.example.com/acme/",
                "authvane.connector.app-slug=acme",
                "authvane.connector.client-id=client-1",
                "authvane.connector.client-secret=secret-1"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            AuthvaneConnectorProperties props = context.getBean(AuthvaneConnectorProperties.class);

            assertThat(props.resolvedIssuerUri()).isEqualTo(URI.create("https://public.example.com/acme"));
            assertThat(props.jwksUri()).isEqualTo(URI.create("https://auth.example.com/acme/.well-known/jwks.json"));
        });
    }

    static Stream<String> missingRequiredProperties() {
        return Stream.of(
                "authvane.connector.base-url",
                "authvane.connector.app-slug",
                "authvane.connector.client-id",
                "authvane.connector.client-secret"
        );
    }

    @ParameterizedTest
    @MethodSource("missingRequiredProperties")
    void contextFailsWhenRequiredFieldIsMissing(String missingProperty) {
        ApplicationContextRunner customRunner = runner.withPropertyValues(
                "authvane.connector.base-url=https://auth.example.com",
                "authvane.connector.app-slug=acme",
                "authvane.connector.client-id=client-1",
                "authvane.connector.client-secret=secret-1"
        );

        if ("authvane.connector.base-url".equals(missingProperty)) {
            customRunner = runner.withPropertyValues(
                    "authvane.connector.app-slug=acme",
                    "authvane.connector.client-id=client-1",
                    "authvane.connector.client-secret=secret-1"
            );
        } else if ("authvane.connector.app-slug".equals(missingProperty)) {
            customRunner = runner.withPropertyValues(
                    "authvane.connector.base-url=https://auth.example.com",
                    "authvane.connector.client-id=client-1",
                    "authvane.connector.client-secret=secret-1"
            );
        } else if ("authvane.connector.client-id".equals(missingProperty)) {
            customRunner = runner.withPropertyValues(
                    "authvane.connector.base-url=https://auth.example.com",
                    "authvane.connector.app-slug=acme",
                    "authvane.connector.client-secret=secret-1"
            );
        } else if ("authvane.connector.client-secret".equals(missingProperty)) {
            customRunner = runner.withPropertyValues(
                    "authvane.connector.base-url=https://auth.example.com",
                    "authvane.connector.app-slug=acme",
                    "authvane.connector.client-id=client-1"
            );
        }

        customRunner.run(context -> assertThat(context).hasFailed());
    }

    @Test
    void toStringMasksClientSecret() {
        runner.withPropertyValues(
                "authvane.connector.base-url=https://auth.example.com",
                "authvane.connector.app-slug=acme",
                "authvane.connector.client-id=client-1",
                "authvane.connector.client-secret=super-secret-value"
        ).run(context -> {
            assertThat(context).hasNotFailed();
            AuthvaneConnectorProperties props = context.getBean(AuthvaneConnectorProperties.class);

            String str = props.toString();
            assertThat(str).contains("clientSecret=******");
            assertThat(str).doesNotContain("super-secret-value");
        });
    }
}
