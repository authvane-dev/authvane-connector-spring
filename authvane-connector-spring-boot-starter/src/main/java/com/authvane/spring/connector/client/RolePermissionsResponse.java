package com.authvane.spring.connector.client;

import java.util.List;
import java.util.Map;

/** Mirrors the role permissions map returned by GET /v1/{appSlug}/service/role-permissions in contracts/openapi.json. */
public record RolePermissionsResponse(Map<String, List<String>> roles) {

    public RolePermissionsResponse {
        roles = roles == null ? Map.of() : Map.copyOf(roles);
    }
}
