package com.company.brehon.connector.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.brehon.connector.config.BrehonConnectorProperties;
import com.company.brehon.connector.support.FakeBrehonServer;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.gen.RSAKeyGenerator;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtValidationException;
import org.springframework.web.client.RestTemplate;

class BrehonJwtDecoderTest {

    private static FakeBrehonServer server;
    private static BrehonConnectorProperties properties;
    private static JwtDecoder decoder;

    @BeforeAll
    static void setUpAll() {
        server = FakeBrehonServer.start();
        properties = new BrehonConnectorProperties(
                true,
                URI.create(server.baseUrl()),
                null,
                FakeBrehonServer.APP_SLUG,
                FakeBrehonServer.CLIENT_ID,
                FakeBrehonServer.CLIENT_SECRET,
                null,
                Duration.ofSeconds(60),
                new BrehonConnectorProperties.Http(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                new BrehonConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new BrehonConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new BrehonConnectorProperties.Security(true, List.of())
        );
        decoder = BrehonJwtDecoderFactory.create(properties, new RestTemplate());
    }

    @AfterAll
    static void tearDownAll() {
        server.close();
    }

    @BeforeEach
    void reset() {
        server.reset();
    }

    @Test
    void defaultTokenDecodesSuccessfully() {
        String tokenStr = server.tokens().build();
        Jwt jwt = decoder.decode(tokenStr);

        assertThat(jwt).isNotNull();
        assertThat(jwt.getSubject()).isNotNull();
    }

    @Test
    void expiredWithinClockSkewAcceptedExpiredBeyondRejected() {
        // Expired 30 seconds ago -> accepted with 60s skew
        String token30s = server.tokens().expiresAt(Instant.now().minus(30, ChronoUnit.SECONDS)).build();
        Jwt jwt30 = decoder.decode(token30s);
        assertThat(jwt30).isNotNull();

        // Expired 120 seconds ago -> rejected
        String token120s = server.tokens().expiresAt(Instant.now().minus(120, ChronoUnit.SECONDS)).build();
        assertThatThrownBy(() -> decoder.decode(token120s))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void differentIssuerRejected() {
        String token = server.tokens().issuer("https://wrong-issuer.com").build();
        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void typeNotAtPlusJwtRejected() {
        String tokenJwt = server.tokens().type("JWT").build();
        assertThatThrownBy(() -> decoder.decode(tokenJwt))
                .isInstanceOf(Exception.class);

        String tokenNoTyp = server.tokens().type(null).build();
        assertThatThrownBy(() -> decoder.decode(tokenNoTyp))
                .isInstanceOf(Exception.class);
    }

    @Test
    void signedWithUnknownKeyRejected() throws Exception {
        RSAKey unknownKey = new RSAKeyGenerator(2048).keyID("unknown-key").generate();
        String token = server.tokens().signedWith(unknownKey).build();

        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(BadJwtException.class);
    }

    @ParameterizedTest
    @ValueSource(strings = {"tenant_id", "role_ids", "app_id", "client_id"})
    void missingRequiredClaimRejected(String missingClaim) {
        String token = server.tokens().withoutClaim(missingClaim).build();
        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void nonUuidInRoleIdsRejected() {
        String token = server.tokens().roleIdsStrings("not-a-uuid").build();
        assertThatThrownBy(() -> decoder.decode(token))
                .isInstanceOf(JwtValidationException.class);
    }

    @Test
    void keyRotationSupportedWithoutRecreatingDecoder() {
        String token1 = server.tokens().build();
        Jwt jwt1 = decoder.decode(token1);
        assertThat(jwt1).isNotNull();

        server.rotateKey();

        String token2 = server.tokens().build();
        Jwt jwt2 = decoder.decode(token2);
        assertThat(jwt2).isNotNull();

        // token1 still decodes
        Jwt jwt1Again = decoder.decode(token1);
        assertThat(jwt1Again).isNotNull();
    }

    @Test
    void audienceValidationWhenConfigured() {
        BrehonConnectorProperties audProps = new BrehonConnectorProperties(
                true,
                URI.create(server.baseUrl()),
                null,
                FakeBrehonServer.APP_SLUG,
                FakeBrehonServer.CLIENT_ID,
                FakeBrehonServer.CLIENT_SECRET,
                "billing",
                Duration.ofSeconds(60),
                new BrehonConnectorProperties.Http(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                new BrehonConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new BrehonConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new BrehonConnectorProperties.Security(true, List.of())
        );
        JwtDecoder audDecoder = BrehonJwtDecoderFactory.create(audProps, new RestTemplate());

        String validAudToken = server.tokens().audience("billing").build();
        assertThat(audDecoder.decode(validAudToken)).isNotNull();

        String invalidAudToken = server.tokens().audience("other").build();
        assertThatThrownBy(() -> audDecoder.decode(invalidAudToken))
                .isInstanceOf(JwtValidationException.class);

        // When audience config is null, aud: other is accepted
        assertThat(decoder.decode(invalidAudToken)).isNotNull();
    }
}
