package com.company.brehon.connector.permission;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.brehon.connector.client.BrehonServiceClient;
import com.company.brehon.connector.config.BrehonConnectorAutoConfiguration;
import com.company.brehon.connector.config.BrehonConnectorProperties;
import com.company.brehon.connector.support.FakeBrehonServer;
import com.company.brehon.connector.support.MutableClock;
import java.net.URI;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class CachingPermissionResolverTest {

    private static FakeBrehonServer server;
    private static BrehonServiceClient client;
    private static BrehonConnectorProperties properties;

    @BeforeAll
    static void setUpAll() {
        server = FakeBrehonServer.start();
        properties = new BrehonConnectorProperties(
                true,
                URI.create(server.baseUrl()),
                null,
                FakeBrehonServer.APP_SLUG,
                FakeBrehonServer.CLIENT_ID,
                FakeBrehonServer.CLIENT_SECRET,
                null,
                Duration.ofSeconds(60),
                new BrehonConnectorProperties.Http(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                new BrehonConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new BrehonConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new BrehonConnectorProperties.Security(true, List.of())
        );
        client = new BrehonServiceClient(properties, BrehonConnectorAutoConfiguration.brehonRequestFactory(properties));
    }

    @AfterAll
    static void tearDownAll() {
        server.close();
    }

    @BeforeEach
    void reset() {
        server.reset();
    }

    @Test
    void initialCallSendsRequestAndCachesResultFor59Seconds() {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        UUID role1 = UUID.randomUUID();
        UUID role2 = UUID.randomUUID();
        server.rolePermissions.put(role1, List.of("invoice:read"));
        server.rolePermissions.put(role2, List.of("invoice:create"));

        Set<String> perms = resolver.permissionsFor(List.of(role1, role2));
        assertThat(perms).containsExactlyInAnyOrder("invoice:read", "invoice:create");
        assertThat(server.rolePermissionCalls.get()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(59));
        Set<String> perms2 = resolver.permissionsFor(List.of(role1, role2));
        assertThat(perms2).containsExactlyInAnyOrder("invoice:read", "invoice:create");
        assertThat(server.rolePermissionCalls.get()).isEqualTo(1);
    }

    @Test
    void callAfter61SecondsRevalidatesWithIfNoneMatch() {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        UUID role1 = UUID.randomUUID();
        server.rolePermissions.put(role1, List.of("invoice:read"));

        resolver.permissionsFor(List.of(role1));
        assertThat(server.rolePermissionCalls.get()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(61));
        Set<String> perms = resolver.permissionsFor(List.of(role1));
        assertThat(perms).containsExactly("invoice:read");
        assertThat(server.rolePermissionCalls.get()).isEqualTo(2);

        // Advance 59s more -> cached
        clock.advance(Duration.ofSeconds(59));
        resolver.permissionsFor(List.of(role1));
        assertThat(server.rolePermissionCalls.get()).isEqualTo(2);
    }

    @Test
    void modifiedRolePermissionsReflectedAfterExpiration() {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        UUID role1 = UUID.randomUUID();
        server.rolePermissions.put(role1, List.of("invoice:read"));

        resolver.permissionsFor(List.of(role1));

        server.rolePermissions.put(role1, List.of("invoice:read", "invoice:delete"));
        clock.advance(Duration.ofSeconds(61));

        Set<String> perms = resolver.permissionsFor(List.of(role1));
        assertThat(perms).containsExactlyInAnyOrder("invoice:read", "invoice:delete");
        assertThat(server.rolePermissionCalls.get()).isEqualTo(2);
    }

    @Test
    void emptyRoleListReturnsEmptySetWithoutCallingBrehon() {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        Set<String> perms = resolver.permissionsFor(List.of());
        assertThat(perms).isEmpty();
        assertThat(server.rolePermissionCalls.get()).isEqualTo(0);
    }

    @Test
    void orderAndDuplicatesShareSingleCacheKey() {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        UUID r1 = UUID.randomUUID();
        UUID r2 = UUID.randomUUID();
        server.rolePermissions.put(r1, List.of("p1"));
        server.rolePermissions.put(r2, List.of("p2"));

        resolver.permissionsFor(List.of(r1, r2));
        assertThat(server.rolePermissionCalls.get()).isEqualTo(1);

        resolver.permissionsFor(List.of(r2, r1, r2));
        assertThat(server.rolePermissionCalls.get()).isEqualTo(1);
    }

    @Test
    void concurrentRequestsForSameKeyShareSingleBrehonCall() throws Exception {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        UUID role = UUID.randomUUID();
        server.rolePermissions.put(role, List.of("p1"));

        int threadCount = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threadCount);
        CountDownLatch startLatch = new CountDownLatch(1);
        List<Future<Set<String>>> futures = new ArrayList<>();

        for (int i = 0; i < threadCount; i++) {
            futures.add(executor.submit(() -> {
                startLatch.await();
                return resolver.permissionsFor(List.of(role));
            }));
        }

        startLatch.countDown();
        for (Future<Set<String>> f : futures) {
            Set<String> result = f.get(10, TimeUnit.SECONDS);
            assertThat(result).containsExactly("p1");
        }
        executor.shutdown();

        assertThat(server.rolePermissionCalls.get()).isEqualTo(1);
    }

    @Test
    void staleIfErrorReturnsOldPermissionsWhenBrehonFailsWithinStaleWindow() {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        UUID role = UUID.randomUUID();
        server.rolePermissions.put(role, List.of("invoice:read"));

        resolver.permissionsFor(List.of(role));
        assertThat(server.rolePermissionCalls.get()).isEqualTo(1);

        // Brehon goes down
        server.rolePermissionStatus = 503;

        // Advance 61 seconds -> past maxAge (60s), within staleIfError (5m)
        clock.advance(Duration.ofSeconds(61));
        Set<String> perms = resolver.permissionsFor(List.of(role));
        assertThat(perms).containsExactly("invoice:read");

        // Advance beyond 60s + 5m (e.g. 60 + 301 seconds)
        clock.advance(Duration.ofSeconds(301));
        assertThatThrownBy(() -> resolver.permissionsFor(List.of(role)))
                .isInstanceOf(PermissionResolutionUnavailableException.class);
    }

    @Test
    void zeroStaleIfErrorThrowsImmediatelyWhenExpiredAndBrehonFails() {
        BrehonConnectorProperties.PermissionCache zeroStale = new BrehonConnectorProperties.PermissionCache(
                Duration.ofSeconds(60), Duration.ZERO, 10000L);
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, zeroStale, clock);

        UUID role = UUID.randomUUID();
        server.rolePermissions.put(role, List.of("invoice:read"));

        resolver.permissionsFor(List.of(role));

        server.rolePermissionStatus = 503;
        clock.advance(Duration.ofSeconds(61));

        assertThatThrownBy(() -> resolver.permissionsFor(List.of(role)))
                .isInstanceOf(PermissionResolutionUnavailableException.class);
    }

    @Test
    void emptyCacheWithBrehon503ThrowsUnavailableException() {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        server.rolePermissionStatus = 503;

        assertThatThrownBy(() -> resolver.permissionsFor(List.of(UUID.randomUUID())))
                .isInstanceOf(PermissionResolutionUnavailableException.class);
    }

    @Test
    void maxAgeAdvertisedByBrehonRespected() {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        server.maxAgeSeconds = 10;
        UUID role = UUID.randomUUID();
        server.rolePermissions.put(role, List.of("p1"));

        resolver.permissionsFor(List.of(role));
        assertThat(server.rolePermissionCalls.get()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(9));
        resolver.permissionsFor(List.of(role));
        assertThat(server.rolePermissionCalls.get()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(2)); // total 11s -> revalidates
        resolver.permissionsFor(List.of(role));
        assertThat(server.rolePermissionCalls.get()).isEqualTo(2);
    }

    @Test
    void chunksRequestsWhenRoleIdsExceed100() {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        List<UUID> roles = new ArrayList<>();
        for (int i = 0; i < 150; i++) {
            UUID id = UUID.randomUUID();
            roles.add(id);
            server.rolePermissions.put(id, List.of("perm-" + i));
        }

        Set<String> perms = resolver.permissionsFor(roles);

        assertThat(server.rolePermissionCalls.get()).isEqualTo(2);
        assertThat(server.receivedRoleIdQueries).hasSize(2);
        assertThat(server.receivedRoleIdQueries.get(0).split(",")).hasSize(100);
        assertThat(server.receivedRoleIdQueries.get(1).split(",")).hasSize(50);
        assertThat(perms).hasSize(150);
    }

    @Test
    void unknownRoleInBrehonIgnoredSilently() {
        MutableClock clock = new MutableClock(Instant.now());
        CachingPermissionResolver resolver = new CachingPermissionResolver(client, properties.permissionCache(), clock);

        UUID known = UUID.randomUUID();
        UUID unknown = UUID.randomUUID();
        server.rolePermissions.put(known, List.of("known:perm"));

        Set<String> perms = resolver.permissionsFor(List.of(known, unknown));
        assertThat(perms).containsExactly("known:perm");
    }
}
