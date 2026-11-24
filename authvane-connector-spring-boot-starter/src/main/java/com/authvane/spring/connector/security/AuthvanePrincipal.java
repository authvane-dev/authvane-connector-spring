package com.authvane.spring.connector.security;

import java.util.List;
import java.util.UUID;

/**
 * Identity of the caller, taken from a validated Authvane access token.
 *
 * @param userId value of the {@code sub} claim
 * @param tenantId tenant of the caller; the only trusted source of tenant information
 * @param roleIds role ids from the {@code role_ids} claim, used to resolve permissions
 * @param roleNames role names from the {@code roles} claim, for display only
 */
public record AuthvanePrincipal(
        UUID userId,
        UUID appId,
        UUID tenantId,
        String clientId,
        List<UUID> roleIds,
        List<String> roleNames) {

    public AuthvanePrincipal {
        roleIds = List.copyOf(roleIds);
        roleNames = List.copyOf(roleNames);
    }
}
