package com.authvane.spring.connector.client;

import java.util.List;

/** Mirrors the PermissionSyncRequest schema in contracts/openapi.json. */
public record PermissionSyncRequest(List<PermissionSyncItem> permissions) {

    public PermissionSyncRequest {
        permissions = permissions == null ? List.of() : List.copyOf(permissions);
    }
}
