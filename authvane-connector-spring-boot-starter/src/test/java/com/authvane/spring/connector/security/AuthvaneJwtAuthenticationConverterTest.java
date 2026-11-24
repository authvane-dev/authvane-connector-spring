package com.authvane.spring.connector.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.security.oauth2.jwt.Jwt;

class AuthvaneJwtAuthenticationConverterTest {

    private final AuthvaneJwtAuthenticationConverter converter = new AuthvaneJwtAuthenticationConverter();

    @Test
    void convertsValidJwtToAuthvanePrincipalWithSortedRoleIds() {
        UUID sub = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();
        UUID role1 = UUID.fromString("00000000-0000-0000-0000-000000000002");
        UUID role2 = UUID.fromString("00000000-0000-0000-0000-000000000001");

        Jwt jwt = Jwt.withTokenValue("mock-token")
                .header("alg", "RS256")
                .header("typ", "at+jwt")
                .subject(sub.toString())
                .claim("app_id", appId.toString())
                .claim("tenant_id", tenantId.toString())
                .claim("client_id", "web-client")
                .claim("role_ids", List.of(role1.toString(), role2.toString()))
                .claim("roles", List.of("Admin", "BillingManager"))
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        AuthvaneAuthenticationToken auth = converter.convert(jwt);

        assertThat(auth).isNotNull();
        assertThat(auth.isAuthenticated()).isTrue();
        assertThat(auth.getName()).isEqualTo(sub.toString());

        AuthvanePrincipal principal = auth.getPrincipal();
        assertThat(principal.userId()).isEqualTo(sub);
        assertThat(principal.appId()).isEqualTo(appId);
        assertThat(principal.tenantId()).isEqualTo(tenantId);
        assertThat(principal.clientId()).isEqualTo("web-client");
        assertThat(principal.roleIds()).containsExactly(role2, role1);
        assertThat(principal.roleNames()).containsExactly("Admin", "BillingManager");
    }

    @Test
    void missingRolesClaimProducesEmptyRoleNamesList() {
        UUID sub = UUID.randomUUID();
        UUID appId = UUID.randomUUID();
        UUID tenantId = UUID.randomUUID();

        Jwt jwt = Jwt.withTokenValue("mock-token")
                .header("alg", "RS256")
                .header("typ", "at+jwt")
                .subject(sub.toString())
                .claim("app_id", appId.toString())
                .claim("tenant_id", tenantId.toString())
                .claim("client_id", "web-client")
                .claim("role_ids", List.of())
                .issuedAt(Instant.now())
                .expiresAt(Instant.now().plusSeconds(3600))
                .build();

        AuthvaneAuthenticationToken auth = converter.convert(jwt);

        assertThat(auth.getPrincipal().roleNames()).isEmpty();
    }
}
