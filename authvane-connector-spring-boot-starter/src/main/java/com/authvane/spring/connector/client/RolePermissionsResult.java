package com.authvane.spring.connector.client;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

public sealed interface RolePermissionsResult {

    /** Max-age advertised by Authvane in the Cache-Control header, if any. */
    Optional<Duration> maxAge();

    record Modified(Map<UUID, List<String>> roles, @Nullable String etag, Optional<Duration> maxAge)
            implements RolePermissionsResult {
        public Modified {
            roles = Map.copyOf(roles);
        }
    }

    record NotModified(Optional<Duration> maxAge) implements RolePermissionsResult {}
}
