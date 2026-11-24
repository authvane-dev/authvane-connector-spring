package com.authvane.spring.connector.client;

import java.util.List;
import org.jspecify.annotations.Nullable;

/** Mirrors the PermissionSyncItem schema in contracts/openapi.json. */
public record PermissionSyncItem(
        String name, String group, @Nullable String description, List<PermissionSyncEndpoint> endpoints) {

    public PermissionSyncItem {
        endpoints = endpoints == null ? List.of() : List.copyOf(endpoints);
    }
}
