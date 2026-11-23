package com.company.uaa.connector.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import com.company.uaa.connector.catalog.PermissionCatalog;
import com.company.uaa.connector.catalog.PermissionCatalogHolder;
import com.company.uaa.connector.catalog.PermissionDefinition;
import com.company.uaa.connector.security.UaaAuthenticationToken;
import com.company.uaa.connector.security.UaaPrincipal;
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

class UaaPermissionsTest {

    private PermissionResolver resolver;
    private PermissionCatalogHolder catalogHolder;
    private UaaPermissions uaaPermissions;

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

        uaaPermissions = new UaaPermissions(resolver, catalogHolder);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void hasReturnsTrueAndRequirePassesWhenPermissionGranted() {
        UUID roleId = UUID.randomUUID();
        UaaPrincipal principal = new UaaPrincipal(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "client", List.of(roleId), List.of());
        Jwt jwt = mock(Jwt.class);
        UaaAuthenticationToken auth = new UaaAuthenticationToken(principal, jwt);
        SecurityContextHolder.getContext().setAuthentication(auth);

        when(resolver.permissionsFor(List.of(roleId))).thenReturn(Set.of("invoice:read"));

        assertThat(uaaPermissions.has("invoice:read")).isTrue();
        uaaPermissions.require("invoice:read");
    }

    @Test
    void hasReturnsFalseAndRequireThrowsWhenPermissionMissing() {
        UUID roleId = UUID.randomUUID();
        UaaPrincipal principal = new UaaPrincipal(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), "client", List.of(roleId), List.of());
        Jwt jwt = mock(Jwt.class);
        UaaAuthenticationToken auth = new UaaAuthenticationToken(principal, jwt);
        SecurityContextHolder.getContext().setAuthentication(auth);

        when(resolver.permissionsFor(List.of(roleId))).thenReturn(Set.of("invoice:read"));

        assertThat(uaaPermissions.has("invoice:delete")).isFalse();
        assertThatThrownBy(() -> uaaPermissions.require("invoice:delete"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("Missing permission invoice:delete");
    }

    @Test
    void emptySecurityContextReturnsFalseWithoutCallingResolver() {
        SecurityContextHolder.clearContext();

        assertThat(uaaPermissions.has("invoice:read")).isFalse();
        verifyNoInteractions(resolver);
    }

    @Test
    void undeclaredPermissionThrowsIllegalArgumentException() {
        assertThatThrownBy(() -> uaaPermissions.has("unknown:permission"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("Permission 'unknown:permission' is not declared with @AppPermission or @DeclaredPermission");
    }
}
