package com.authvane.spring.connector.permission;

import com.authvane.spring.connector.client.RolePermissionsResult;
import com.authvane.spring.connector.client.AuthvaneClientException;
import com.authvane.spring.connector.client.AuthvaneServiceClient;
import com.authvane.spring.connector.config.AuthvaneConnectorProperties;
import com.github.benmanes.caffeine.cache.Cache;
import com.github.benmanes.caffeine.cache.Caffeine;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.locks.ReentrantLock;
import org.jspecify.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class CachingPermissionResolver implements PermissionResolver {

    private static final Logger log = LoggerFactory.getLogger(CachingPermissionResolver.class);
    private static final int LOCK_STRIPES = 64;

    private final AuthvaneServiceClient client;
    private final Clock clock;
    private final Duration defaultMaxAge;
    private final Duration staleIfError;
    private final Cache<List<UUID>, CachedPermissions> cache;
    private final ReentrantLock[] locks = new ReentrantLock[LOCK_STRIPES];

    public CachingPermissionResolver(
            AuthvaneServiceClient client, AuthvaneConnectorProperties.PermissionCache settings, Clock clock) {
        this.client = client;
        this.clock = clock;
        this.defaultMaxAge = settings.defaultMaxAge();
        this.staleIfError = settings.staleIfError();
        this.cache = Caffeine.newBuilder()
                .maximumSize(settings.maximumSize())
                .expireAfterAccess(Duration.ofHours(1))
                .build();
        for (int i = 0; i < LOCK_STRIPES; i++) {
            locks[i] = new ReentrantLock();
        }
    }

    @Override
    public Set<String> permissionsFor(List<UUID> roleIds) {
        if (roleIds.isEmpty()) {
            return Set.of();
        }
        List<UUID> key = roleIds.stream().distinct().sorted().toList();
        CachedPermissions cached = cache.getIfPresent(key);
        if (cached != null && cached.isFresh(clock.instant())) {
            return cached.permissions();
        }
        ReentrantLock lock = locks[Math.floorMod(key.hashCode(), LOCK_STRIPES)];
        lock.lock();
        try {
            cached = cache.getIfPresent(key);
            Instant now = clock.instant();
            if (cached != null && cached.isFresh(now)) {
                return cached.permissions();
            }
            try {
                CachedPermissions refreshed = fetch(key, cached, now);
                cache.put(key, refreshed);
                return refreshed.permissions();
            } catch (AuthvaneClientException e) {
                if (cached != null && cached.isUsableAfterError(now, staleIfError)) {
                    log.warn("Using stale permissions for {} roles because Authvane is unavailable: {}",
                            key.size(), e.getMessage());
                    return cached.permissions();
                }
                throw new PermissionResolutionUnavailableException("Permissions could not be resolved from Authvane", e);
            }
        } finally {
            lock.unlock();
        }
    }

    private CachedPermissions fetch(List<UUID> key, @Nullable CachedPermissions previous, Instant now) {
        if (key.size() > AuthvaneServiceClient.MAX_ROLE_IDS_PER_REQUEST) {
            return fetchInChunks(key, now);
        }
        RolePermissionsResult result = client.fetchRolePermissions(key, previous == null ? null : previous.etag());
        Duration maxAge = result.maxAge().orElse(defaultMaxAge);
        return switch (result) {
            case RolePermissionsResult.NotModified notModified -> Objects.requireNonNull(previous).revalidated(now, maxAge);
            case RolePermissionsResult.Modified modified ->
                    new CachedPermissions(union(modified.roles()), modified.etag(), now, maxAge);
        };
    }

    private CachedPermissions fetchInChunks(List<UUID> key, Instant now) {
        Set<String> permissions = new HashSet<>();
        Duration maxAge = defaultMaxAge;
        for (int start = 0; start < key.size(); start += AuthvaneServiceClient.MAX_ROLE_IDS_PER_REQUEST) {
            List<UUID> chunk = key.subList(start, Math.min(start + AuthvaneServiceClient.MAX_ROLE_IDS_PER_REQUEST, key.size()));
            RolePermissionsResult result = client.fetchRolePermissions(chunk, null);
            if (result instanceof RolePermissionsResult.Modified modified) {
                permissions.addAll(union(modified.roles()));
                maxAge = modified.maxAge().filter(value -> value.compareTo(defaultMaxAge) < 0).orElse(maxAge);
            }
        }
        return new CachedPermissions(Set.copyOf(permissions), null, now, maxAge);
    }

    private static Set<String> union(Map<UUID, List<String>> roles) {
        Set<String> permissions = new HashSet<>();
        roles.values().forEach(permissions::addAll);
        return Set.copyOf(permissions);
    }

    record CachedPermissions(Set<String> permissions, @Nullable String etag, Instant validatedAt, Duration maxAge) {

        boolean isFresh(Instant now) {
            return now.isBefore(validatedAt.plus(maxAge));
        }

        boolean isUsableAfterError(Instant now, Duration staleIfError) {
            return !now.isAfter(validatedAt.plus(maxAge).plus(staleIfError));
        }

        CachedPermissions revalidated(Instant now, Duration newMaxAge) {
            return new CachedPermissions(permissions, etag, now, newMaxAge);
        }
    }
}
