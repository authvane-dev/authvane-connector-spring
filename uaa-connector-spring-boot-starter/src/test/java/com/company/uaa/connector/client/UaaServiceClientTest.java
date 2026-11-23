package com.company.uaa.connector.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.uaa.connector.config.UaaConnectorAutoConfiguration;
import com.company.uaa.connector.config.UaaConnectorProperties;
import com.company.uaa.connector.support.FakeUaaServer;
import java.net.URI;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.ClientHttpRequestFactory;

class UaaServiceClientTest {

    private static FakeUaaServer server;
    private static UaaServiceClient client;
    private static UaaConnectorProperties properties;

    @BeforeAll
    static void setUpAll() {
        server = FakeUaaServer.start();
        properties = new UaaConnectorProperties(
                true,
                URI.create(server.baseUrl()),
                null,
                FakeUaaServer.APP_SLUG,
                FakeUaaServer.CLIENT_ID,
                FakeUaaServer.CLIENT_SECRET,
                null,
                Duration.ofSeconds(60),
                new UaaConnectorProperties.Http(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                new UaaConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new UaaConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new UaaConnectorProperties.Security(true, List.of())
        );
        client = new UaaServiceClient(properties, UaaConnectorAutoConfiguration.uaaRequestFactory(properties));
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
    void syncPermissionsReturnsCountsAndServerReceivesBody() {
        PermissionSyncRequest request = new PermissionSyncRequest(List.of(
                new PermissionSyncItem("invoice:view", "Invoices", "View invoices",
                        List.of(new PermissionSyncEndpoint("GET", "/invoices")))
        ));

        PermissionSyncResponse response = client.syncPermissions(request);

        assertThat(response.created()).isEqualTo(1);
        assertThat(response.updated()).isEqualTo(0);
        assertThat(response.deprecated()).isEqualTo(0);

        assertThat(server.receivedSyncBodies).hasSize(1);
        assertThat(server.receivedSyncBodies.get(0)).contains("invoice:view");
    }

    @Test
    void syncPermissionsThrowsUaaClientExceptionOn409Conflict() {
        server.syncStatus = 409;
        server.syncErrorBody = "{\"code\":\"permission_owned_by_other_client\"}";

        PermissionSyncRequest request = new PermissionSyncRequest(List.of(
                new PermissionSyncItem("invoice:view", "Invoices", null, List.of())
        ));

        assertThatThrownBy(() -> client.syncPermissions(request))
                .isInstanceOf(UaaClientException.class)
                .satisfies(ex -> {
                    UaaClientException uce = (UaaClientException) ex;
                    assertThat(uce.status()).isEqualTo(409);
                    assertThat(uce.isRetryable()).isFalse();
                    assertThat(uce.responseBody()).contains("permission_owned_by_other_client");
                });
    }

    @Test
    void incorrectClientSecretResultsIn401NonRetryable() {
        UaaConnectorProperties badProps = new UaaConnectorProperties(
                true,
                URI.create(server.baseUrl()),
                null,
                FakeUaaServer.APP_SLUG,
                FakeUaaServer.CLIENT_ID,
                "wrong-secret",
                null,
                Duration.ofSeconds(60),
                new UaaConnectorProperties.Http(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                new UaaConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new UaaConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new UaaConnectorProperties.Security(true, List.of())
        );
        UaaServiceClient badClient = new UaaServiceClient(badProps, UaaConnectorAutoConfiguration.uaaRequestFactory(badProps));

        PermissionSyncRequest request = new PermissionSyncRequest(List.of());

        assertThatThrownBy(() -> badClient.syncPermissions(request))
                .isInstanceOf(UaaClientException.class)
                .satisfies(ex -> {
                    UaaClientException uce = (UaaClientException) ex;
                    assertThat(uce.status()).isEqualTo(401);
                    assertThat(uce.isRetryable()).isFalse();
                });
    }

    @Test
    void closedPortThrowsUaaClientExceptionStatusZeroRetryable() {
        FakeUaaServer temp = FakeUaaServer.start();
        String tempUrl = temp.baseUrl();
        temp.close();

        UaaConnectorProperties unreachableProps = new UaaConnectorProperties(
                true,
                URI.create(tempUrl),
                null,
                FakeUaaServer.APP_SLUG,
                FakeUaaServer.CLIENT_ID,
                FakeUaaServer.CLIENT_SECRET,
                null,
                Duration.ofSeconds(60),
                new UaaConnectorProperties.Http(Duration.ofMillis(500), Duration.ofMillis(500)),
                new UaaConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new UaaConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new UaaConnectorProperties.Security(true, List.of())
        );
        ClientHttpRequestFactory factory = UaaConnectorAutoConfiguration.uaaRequestFactory(unreachableProps);
        UaaServiceClient unreachableClient = new UaaServiceClient(unreachableProps, factory);

        assertThatThrownBy(() -> unreachableClient.syncPermissions(new PermissionSyncRequest(List.of())))
                .isInstanceOf(UaaClientException.class)
                .satisfies(ex -> {
                    UaaClientException uce = (UaaClientException) ex;
                    assertThat(uce.status()).isEqualTo(0);
                    assertThat(uce.isRetryable()).isTrue();
                });
    }

    @Test
    void fetchRolePermissionsInitialModifiedAndSubsequentNotModified() {
        UUID roleId = UUID.randomUUID();
        server.rolePermissions.put(roleId, List.of("invoice:view", "invoice:create"));
        server.maxAgeSeconds = 60;

        RolePermissionsResult initial = client.fetchRolePermissions(List.of(roleId), null);

        assertThat(initial).isInstanceOf(RolePermissionsResult.Modified.class);
        RolePermissionsResult.Modified modified = (RolePermissionsResult.Modified) initial;
        assertThat(modified.roles()).containsKey(roleId);
        assertThat(modified.roles().get(roleId)).containsExactlyInAnyOrder("invoice:view", "invoice:create");
        assertThat(modified.etag()).isNotNull();
        assertThat(modified.maxAge()).contains(Duration.ofSeconds(60));

        RolePermissionsResult notModified = client.fetchRolePermissions(List.of(roleId), modified.etag());
        assertThat(notModified).isInstanceOf(RolePermissionsResult.NotModified.class);
        assertThat(notModified.maxAge()).contains(Duration.ofSeconds(60));
    }

    @Test
    void fetchRolePermissionsServer503ThrowsRetryableException() {
        server.rolePermissionStatus = 503;

        assertThatThrownBy(() -> client.fetchRolePermissions(List.of(UUID.randomUUID()), null))
                .isInstanceOf(UaaClientException.class)
                .satisfies(ex -> {
                    UaaClientException uce = (UaaClientException) ex;
                    assertThat(uce.status()).isEqualTo(503);
                    assertThat(uce.isRetryable()).isTrue();
                });
    }

    @Test
    void fetchRolePermissionsValidatesRoleIdsListSize() {
        assertThatThrownBy(() -> client.fetchRolePermissions(List.of(), null))
                .isInstanceOf(IllegalArgumentException.class);

        List<UUID> tooMany = new ArrayList<>();
        for (int i = 0; i < 101; i++) {
            tooMany.add(UUID.randomUUID());
        }
        assertThatThrownBy(() -> client.fetchRolePermissions(tooMany, null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void maxAgeParsesCacheControlHeader() {
        HttpHeaders h1 = new HttpHeaders();
        h1.set("Cache-Control", "private, max-age=60");
        assertThat(UaaServiceClient.maxAge(h1)).contains(Duration.ofSeconds(60));

        HttpHeaders h2 = new HttpHeaders();
        h2.set("Cache-Control", "no-cache");
        assertThat(UaaServiceClient.maxAge(h2)).isEmpty();

        HttpHeaders h3 = new HttpHeaders();
        assertThat(UaaServiceClient.maxAge(h3)).isEmpty();
    }
}
