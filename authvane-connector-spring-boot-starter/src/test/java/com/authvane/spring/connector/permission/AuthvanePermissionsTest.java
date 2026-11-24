package com.authvane.spring.connector.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.authvane.spring.connector.catalog.PermissionCatalog;
import com.authvane.spring.connector.catalog.PermissionCatalogHolder;
import com.authvane.spring.connector.catalog.PermissionDefinition;
import com.authvane.spring.connector.security.AuthvaneAuthenticationToken;
import com.authvane.spring.connector.security.AuthvanePrincipal;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;

class AuthvanePermissionsTest {

    private PermissionResolver resolver;
    private PermissionCatalogHolder catalogHolder;
    private AuthvanePermissions authvanePermissions;

    @BeforeEach
    void setUp() {
        resolver = mock(PermissionResolver.class);
        catalogHolder = mock(PermissionCatalogHolder.class);

        PermissionCatalog catalog = new PermissionCatalog(
                List.of(
                        new PermissionDefinition("invoice:read", "Invoices", null, List.of()),
                        new PermissionDefinition("invoice:delete", "Invoices", null, List.of())
                ),
                Map.of(),
                List.of()
        );
        when(catalogHolder.catalog()).thenReturn(catalog);

        authvanePermissions = new AuthvanePermissions(resolver, catalogHolder);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void hasReturnsTrueAndRequirePassesWhenPermissionGranted() {
        UUID roleId = UUID.randomUUID();
        AuthvanePrincipal principal = new AuthvanePrincipal(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "client", List.of(roleId), List.of());
        Jwt jwt = mock(Jwt.class);
        AuthvaneAuthenticationToken auth = new AuthvaneAuthenticationToken(principal, jwt);
        SecurityContextHolder.getContext().setAuthentication(auth);

        when(resolver.permissionsFor(List.of(roleId))).thenReturn(Set.of("invoice:read"));

        assertThat(authvanePermissions.has("invoice:read")).isTrue();
        authvanePermissions.require("invoice:read");
    }

    @Test
    void hasReturnsFalseAndRequireThrowsWhenPermissionMissing() {
        UUID roleId = UUID.randomUUID();
        AuthvanePrincipal principal = new AuthvanePrincipal(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "client", List.of(roleId), List.of());
        Jwt jwt = mock(Jwt.class);
        AuthvaneAuthenticationToken auth = new AuthvaneAuthenticationToken(principal, jwt);
        SecurityContextHolder.getContext().setAuthentication(auth);

        when(resolver.permissionsFor(List.of(roleId))).thenReturn(Set.of("invoice:read"));

        assertThat(authvanePermissions.has("invoice:delete")).isFalse();
        assertThatThrownBy(() -> authvanePermissions.require("invoice:delete"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Missing permission invoice:delete");
    }

    @Test
    void emptySecurityContextReturnsFalseWithoutCallingResolver() {
        SecurityContextHolder.clearContext();

        assertThat(authvanePermissions.has("invoice:read")).isFalse();
        verifyNoInteractions(resolver);
    }

    @Test
    void undeclaredPermissionThrowsIllegalArgumentException() {
        assertThatThrownBy(() -> authvanePermissions.has("unknown:permission"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Permission 'unknown:permission' is not declared with @AppPermission or @DeclaredPermission");
    }
}
