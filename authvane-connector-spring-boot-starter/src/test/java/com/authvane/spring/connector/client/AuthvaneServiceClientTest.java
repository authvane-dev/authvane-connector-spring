package com.authvane.spring.connector.client;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.authvane.spring.connector.config.AuthvaneConnectorAutoConfiguration;
import com.authvane.spring.connector.config.AuthvaneConnectorProperties;
import com.authvane.spring.connector.support.FakeAuthvaneServer;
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

class AuthvaneServiceClientTest {

    private static FakeAuthvaneServer server;
    private static AuthvaneServiceClient client;
    private static AuthvaneConnectorProperties properties;

    @BeforeAll
    static void setUpAll() {
        server = FakeAuthvaneServer.start();
        properties = new AuthvaneConnectorProperties(
                true,
                URI.create(server.baseUrl()),
                null,
                FakeAuthvaneServer.APP_SLUG,
                FakeAuthvaneServer.CLIENT_ID,
                FakeAuthvaneServer.CLIENT_SECRET,
                null,
                Duration.ofSeconds(60),
                new AuthvaneConnectorProperties.Http(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                new AuthvaneConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new AuthvaneConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new AuthvaneConnectorProperties.Security(true, List.of())
        );
        client = new AuthvaneServiceClient(properties, AuthvaneConnectorAutoConfiguration.authvaneRequestFactory(properties));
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
    void syncPermissionsThrowsAuthvaneClientExceptionOn409Conflict() {
        server.syncStatus = 409;
        server.syncErrorBody = "{\"code\":\"permission_owned_by_other_client\"}";

        PermissionSyncRequest request = new PermissionSyncRequest(List.of(
                new PermissionSyncItem("invoice:view", "Invoices", null, List.of())
        ));

        assertThatThrownBy(() -> client.syncPermissions(request))
                .isInstanceOf(AuthvaneClientException.class)
                .satisfies(ex -> {
                    AuthvaneClientException uce = (AuthvaneClientException) ex;
                    assertThat(uce.status()).isEqualTo(409);
                    assertThat(uce.isRetryable()).isFalse();
                    assertThat(uce.responseBody()).contains("permission_owned_by_other_client");
                });
    }

    @Test
    void incorrectClientSecretResultsIn401NonRetryable() {
        AuthvaneConnectorProperties badProps = new AuthvaneConnectorProperties(
                true,
                URI.create(server.baseUrl()),
                null,
                FakeAuthvaneServer.APP_SLUG,
                FakeAuthvaneServer.CLIENT_ID,
                "wrong-secret",
                null,
                Duration.ofSeconds(60),
                new AuthvaneConnectorProperties.Http(Duration.ofSeconds(2), Duration.ofSeconds(5)),
                new AuthvaneConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new AuthvaneConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new AuthvaneConnectorProperties.Security(true, List.of())
        );
        AuthvaneServiceClient badClient = new AuthvaneServiceClient(badProps, AuthvaneConnectorAutoConfiguration.authvaneRequestFactory(badProps));

        PermissionSyncRequest request = new PermissionSyncRequest(List.of());

        assertThatThrownBy(() -> badClient.syncPermissions(request))
                .isInstanceOf(AuthvaneClientException.class)
                .satisfies(ex -> {
                    AuthvaneClientException uce = (AuthvaneClientException) ex;
                    assertThat(uce.status()).isEqualTo(401);
                    assertThat(uce.isRetryable()).isFalse();
                });
    }

    @Test
    void closedPortThrowsAuthvaneClientExceptionStatusZeroRetryable() {
        FakeAuthvaneServer temp = FakeAuthvaneServer.start();
        String tempUrl = temp.baseUrl();
        temp.close();

        AuthvaneConnectorProperties unreachableProps = new AuthvaneConnectorProperties(
                true,
                URI.create(tempUrl),
                null,
                FakeAuthvaneServer.APP_SLUG,
                FakeAuthvaneServer.CLIENT_ID,
                FakeAuthvaneServer.CLIENT_SECRET,
                null,
                Duration.ofSeconds(60),
                new AuthvaneConnectorProperties.Http(Duration.ofMillis(500), Duration.ofMillis(500)),
                new AuthvaneConnectorProperties.PermissionSync(true, "General", Duration.ofSeconds(2), Duration.ofMinutes(5)),
                new AuthvaneConnectorProperties.PermissionCache(Duration.ofSeconds(60), Duration.ofMinutes(5), 10000L),
                new AuthvaneConnectorProperties.Security(true, List.of())
        );
        ClientHttpRequestFactory factory = AuthvaneConnectorAutoConfiguration.authvaneRequestFactory(unreachableProps);
        AuthvaneServiceClient unreachableClient = new AuthvaneServiceClient(unreachableProps, factory);

        assertThatThrownBy(() -> unreachableClient.syncPermissions(new PermissionSyncRequest(List.of())))
                .isInstanceOf(AuthvaneClientException.class)
                .satisfies(ex -> {
                    AuthvaneClientException uce = (AuthvaneClientException) ex;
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
                .isInstanceOf(AuthvaneClientException.class)
                .satisfies(ex -> {
                    AuthvaneClientException uce = (AuthvaneClientException) ex;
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
        assertThat(AuthvaneServiceClient.maxAge(h1)).contains(Duration.ofSeconds(60));

        HttpHeaders h2 = new HttpHeaders();
        h2.set("Cache-Control", "no-cache");
        assertThat(AuthvaneServiceClient.maxAge(h2)).isEmpty();

        HttpHeaders h3 = new HttpHeaders();
        assertThat(AuthvaneServiceClient.maxAge(h3)).isEmpty();
    }
}
