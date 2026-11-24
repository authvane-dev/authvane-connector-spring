package com.authvane.spring.connector.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.authvane.spring.connector.config.AuthvaneConnectorProperties;
import com.authvane.spring.connector.support.FakeAuthvaneServer;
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

class AuthvaneJwtDecoderTest {

    private static FakeAuthvaneServer server;
    private static AuthvaneConnectorProperties properties;
    private static JwtDecoder decoder;

    @BeforeAll
    static void setUpAll() {
        server = FakeAuthvaneServer.start();
        properties = new AuthvaneConnectorProperties(
                true,
                URI.create(server.baseUrl()),
                null,
                FakeAuthvaneServer.APP_SLUG,
                FakeAuthvaneServer.CLIENT_ID,
                FakeAuthvaneServer.CLIENT_SECRET,
                null,
                Duration.ofSeconds(60),
                new AuthvaneConnectorProperties.Http(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                new AuthvaneConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new AuthvaneConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new AuthvaneConnectorProperties.Security(true, List.of())
        );
        decoder = AuthvaneJwtDecoderFactory.create(properties, new RestTemplate());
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
        AuthvaneConnectorProperties audProps = new AuthvaneConnectorProperties(
                true,
                URI.create(server.baseUrl()),
                null,
                FakeAuthvaneServer.APP_SLUG,
                FakeAuthvaneServer.CLIENT_ID,
                FakeAuthvaneServer.CLIENT_SECRET,
                "billing",
                Duration.ofSeconds(60),
                new AuthvaneConnectorProperties.Http(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                new AuthvaneConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new AuthvaneConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new AuthvaneConnectorProperties.Security(true, List.of())
        );
        JwtDecoder audDecoder = AuthvaneJwtDecoderFactory.create(audProps, new RestTemplate());

        String validAudToken = server.tokens().audience("billing").build();
        assertThat(audDecoder.decode(validAudToken)).isNotNull();

        String invalidAudToken = server.tokens().audience("other").build();
        assertThatThrownBy(() -> audDecoder.decode(invalidAudToken))
                .isInstanceOf(JwtValidationException.class);

        // When audience config is null, aud: other is accepted
        assertThat(decoder.decode(invalidAudToken)).isNotNull();
    }
}
