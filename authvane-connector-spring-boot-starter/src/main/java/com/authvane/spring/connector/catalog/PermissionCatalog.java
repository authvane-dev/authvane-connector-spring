package com.authvane.spring.connector.catalog;

import java.lang.reflect.Method;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Result of scanning the application for permission annotations.
 *
 * @param permissions every permission to synchronize, sorted by name
 * @param requirements permission name required by each request handler method; handlers without a requirement are absent
 * @param unannotatedEndpoints human readable descriptions of handlers without any permission annotation
 */
public record PermissionCatalog(
        List<PermissionDefinition> permissions,
        Map<Method, String> requirements,
        List<String> unannotatedEndpoints) {

    public PermissionCatalog {
        permissions = List.copyOf(permissions);
        requirements = Map.copyOf(requirements);
        unannotatedEndpoints = List.copyOf(unannotatedEndpoints);
    }

    public static PermissionCatalog empty() {
        return new PermissionCatalog(List.of(), Map.of(), List.of());
    }

    public Set<String> names() {
        return permissions.stream().map(PermissionDefinition::name).collect(Collectors.toCollection(java.util.LinkedHashSet::new));
    }
}
