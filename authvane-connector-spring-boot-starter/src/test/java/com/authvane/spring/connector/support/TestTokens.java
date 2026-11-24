package com.authvane.spring.connector.support;

import com.nimbusds.jose.JOSEException;
import com.nimbusds.jose.JWSAlgorithm;
import com.nimbusds.jose.JWSHeader;
import com.nimbusds.jose.crypto.RSASSASigner;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jwt.JWTClaimsSet;
import com.nimbusds.jwt.SignedJWT;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

public class TestTokens {

    private final RSAKey signingKey;
    private final String defaultIssuer;

    private RSAKey explicitKey;
    private String explicitType = "at+jwt";
    private boolean omitType = false;
    private String issuer;
    private UUID subject = UUID.randomUUID();
    private UUID appId = UUID.randomUUID();
    private UUID tenantId = UUID.randomUUID();
    private String clientId = "web-app";
    private List<String> roles = new ArrayList<>();
    private List<String> roleIds = new ArrayList<>();
    private Instant issuedAt = Instant.now();
    private Instant expiresAt = Instant.now().plus(10, ChronoUnit.MINUTES);
    private String audience;
    private final Map<String, Object> extraClaims = new HashMap<>();
    private final List<String> omittedClaims = new ArrayList<>();

    public TestTokens(RSAKey signingKey, String defaultIssuer) {
        this.signingKey = signingKey;
        this.defaultIssuer = defaultIssuer;
        this.issuer = defaultIssuer;
    }

    public TestTokens subject(UUID subject) {
        this.subject = subject;
        return this;
    }

    public TestTokens appId(UUID appId) {
        this.appId = appId;
        return this;
    }

    public TestTokens tenantId(UUID tenantId) {
        this.tenantId = tenantId;
        return this;
    }

    public TestTokens clientId(String clientId) {
        this.clientId = clientId;
        return this;
    }

    public TestTokens roleIds(UUID... ids) {
        this.roleIds = Arrays.stream(ids).map(UUID::toString).toList();
        return this;
    }

    public TestTokens roleIdsStrings(String... ids) {
        this.roleIds = Arrays.asList(ids);
        return this;
    }

    public TestTokens roles(String... roles) {
        this.roles = Arrays.asList(roles);
        return this;
    }

    public TestTokens issuer(String issuer) {
        this.issuer = issuer;
        return this;
    }

    public TestTokens type(String type) {
        this.explicitType = type;
        this.omitType = (type == null);
        return this;
    }

    public TestTokens expiresAt(Instant expiresAt) {
        this.expiresAt = expiresAt;
        if (this.issuedAt != null && this.expiresAt != null && !this.expiresAt.isAfter(this.issuedAt)) {
            this.issuedAt = this.expiresAt.minus(1, ChronoUnit.HOURS);
        }
        return this;
    }

    public TestTokens audience(String audience) {
        this.audience = audience;
        return this;
    }

    public TestTokens withoutClaim(String claimName) {
        this.omittedClaims.add(claimName);
        return this;
    }

    public TestTokens signedWith(RSAKey key) {
        this.explicitKey = key;
        return this;
    }

    public String build() {
        RSAKey key = explicitKey != null ? explicitKey : signingKey;
        JWSHeader.Builder headerBuilder = new JWSHeader.Builder(JWSAlgorithm.RS256)
                .keyID(key.getKeyID());

        if (!omitType && explicitType != null) {
            headerBuilder.type(new com.nimbusds.jose.JOSEObjectType(explicitType));
        }

        JWTClaimsSet.Builder claimsBuilder = new JWTClaimsSet.Builder();
        if (issuer != null && !omittedClaims.contains("iss")) {
            claimsBuilder.issuer(issuer);
        }
        if (subject != null && !omittedClaims.contains("sub")) {
            claimsBuilder.subject(subject.toString());
        }
        if (issuedAt != null && !omittedClaims.contains("iat")) {
            claimsBuilder.issueTime(Date.from(issuedAt));
        }
        if (expiresAt != null && !omittedClaims.contains("exp")) {
            claimsBuilder.expirationTime(Date.from(expiresAt));
        }
        if (audience != null && !omittedClaims.contains("aud")) {
            claimsBuilder.audience(audience);
        }
        if (!omittedClaims.contains("jti")) {
            claimsBuilder.jwtID(UUID.randomUUID().toString());
        }

        if (!omittedClaims.contains("app_id") && appId != null) {
            claimsBuilder.claim("app_id", appId.toString());
        }
        if (!omittedClaims.contains("tenant_id") && tenantId != null) {
            claimsBuilder.claim("tenant_id", tenantId.toString());
        }
        if (!omittedClaims.contains("client_id") && clientId != null) {
            claimsBuilder.claim("client_id", clientId);
        }
        if (!omittedClaims.contains("roles")) {
            claimsBuilder.claim("roles", roles);
        }
        if (!omittedClaims.contains("role_ids")) {
            claimsBuilder.claim("role_ids", roleIds);
        }

        extraClaims.forEach((k, v) -> {
            if (!omittedClaims.contains(k)) {
                claimsBuilder.claim(k, v);
            }
        });

        SignedJWT signedJWT = new SignedJWT(headerBuilder.build(), claimsBuilder.build());
        try {
            RSASSASigner signer = new RSASSASigner(key.toRSAPrivateKey());
            signedJWT.sign(signer);
            return signedJWT.serialize();
        } catch (JOSEException e) {
            throw new RuntimeException("Failed to sign test token", e);
        }
    }
}
