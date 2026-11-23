package com.company.brehon.connector.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.brehon.connector.catalog.PermissionCatalog;
import com.company.brehon.connector.catalog.PermissionCatalogHolder;
import com.company.brehon.connector.catalog.PermissionDefinition;
import com.company.brehon.connector.security.BrehonAuthenticationToken;
import com.company.brehon.connector.security.BrehonPrincipal;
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

class BrehonPermissionsTest {

    private PermissionResolver resolver;
    private PermissionCatalogHolder catalogHolder;
    private BrehonPermissions brehonPermissions;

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

        brehonPermissions = new BrehonPermissions(resolver, catalogHolder);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void hasReturnsTrueAndRequirePassesWhenPermissionGranted() {
        UUID roleId = UUID.randomUUID();
        BrehonPrincipal principal = new BrehonPrincipal(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "client", List.of(roleId), List.of());
        Jwt jwt = mock(Jwt.class);
        BrehonAuthenticationToken auth = new BrehonAuthenticationToken(principal, jwt);
        SecurityContextHolder.getContext().setAuthentication(auth);

        when(resolver.permissionsFor(List.of(roleId))).thenReturn(Set.of("invoice:read"));

        assertThat(brehonPermissions.has("invoice:read")).isTrue();
        brehonPermissions.require("invoice:read");
    }

    @Test
    void hasReturnsFalseAndRequireThrowsWhenPermissionMissing() {
        UUID roleId = UUID.randomUUID();
        BrehonPrincipal principal = new BrehonPrincipal(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "client", List.of(roleId), List.of());
        Jwt jwt = mock(Jwt.class);
        BrehonAuthenticationToken auth = new BrehonAuthenticationToken(principal, jwt);
        SecurityContextHolder.getContext().setAuthentication(auth);

        when(resolver.permissionsFor(List.of(roleId))).thenReturn(Set.of("invoice:read"));

        assertThat(brehonPermissions.has("invoice:delete")).isFalse();
        assertThatThrownBy(() -> brehonPermissions.require("invoice:delete"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Missing permission invoice:delete");
    }

    @Test
    void emptySecurityContextReturnsFalseWithoutCallingResolver() {
        SecurityContextHolder.clearContext();

        assertThat(brehonPermissions.has("invoice:read")).isFalse();
        verifyNoInteractions(resolver);
    }

    @Test
    void undeclaredPermissionThrowsIllegalArgumentException() {
        assertThatThrownBy(() -> brehonPermissions.has("unknown:permission"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Permission 'unknown:permission' is not declared with @AppPermission or @DeclaredPermission");
    }
}
