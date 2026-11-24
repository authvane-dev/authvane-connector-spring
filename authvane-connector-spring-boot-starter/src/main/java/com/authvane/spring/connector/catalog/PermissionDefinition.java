package com.authvane.spring.connector.catalog;

import java.util.List;
import org.jspecify.annotations.Nullable;

public record PermissionDefinition(
        String name, String group, @Nullable String description, List<EndpointRef> endpoints) {

    public PermissionDefinition {
        endpoints = List.copyOf(endpoints);
    }
}
