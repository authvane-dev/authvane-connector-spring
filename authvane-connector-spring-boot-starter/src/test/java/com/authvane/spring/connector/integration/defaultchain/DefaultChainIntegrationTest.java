package com.authvane.spring.connector.integration.defaultchain;

import static org.assertj.core.api.Assertions.assertThat;

import com.authvane.spring.connector.support.FakeAuthvaneServer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(classes = DefaultChainTestApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class DefaultChainIntegrationTest {

    private static FakeAuthvaneServer server;
    private static CountDownLatch startupSyncLatch;

    @LocalServerPort
    private int port;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    @BeforeAll
    static void setUpAll() {
        server = FakeAuthvaneServer.start();
        startupSyncLatch = server.expectSyncCalls(1);
    }

    @AfterAll
    static void tearDownAll() {
        server.close();
    }

    @DynamicPropertySource
    static void configureProperties(DynamicPropertyRegistry registry) {
        registry.add("authvane.connector.base-url", server::baseUrl);
        registry.add("authvane.connector.app-slug", () -> FakeAuthvaneServer.APP_SLUG);
        registry.add("authvane.connector.client-id", () -> FakeAuthvaneServer.CLIENT_ID);
        registry.add("authvane.connector.client-secret", () -> FakeAuthvaneServer.CLIENT_SECRET);
        registry.add("authvane.connector.security.public-paths[0]", () -> "/public/**");
    }

    private String url(String path) {
        return "http://127.0.0.1:" + port + path;
    }

    @Test
    void requestWithoutTokenReceives401ProblemDetailsAndWwwAuthenticateHeader() throws Exception {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url("/invoices/1"))).GET().build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
        assertThat(response.headers().firstValue("Content-Type").orElse("")).contains("application/problem+json");
        assertThat(response.headers().firstValue("WWW-Authenticate")).isPresent();
        assertThat(response.headers().firstValue("WWW-Authenticate").get()).startsWith("Bearer");
        assertThat(response.body()).contains("\"code\":\"unauthorized\"");
    }

    @Test
    void requestWithMalformedTokenReceives401() throws Exception {
        HttpRequest request = HttpRequest.newBuilder().uri(URI.create(url("/invoices/1")))
                .header("Authorization", "Bearer not.a.valid.jwt")
                .GET().build();
        HttpResponse<String> response = httpClient.send(request, HttpResponse.BodyHandlers.ofString());

        assertThat(response.statusCode()).isEqualTo(401);
    }

    @Test
    void userWithInvoiceReadAllowedGetInvoiceDeniedDelete() throws Exception {
        UUID roleRead = UUID.randomUUID();
        server.rolePermissions.put(roleRead, List.of("invoice:read"));

        String token = server.tokens().roleIds(roleRead).build();

        HttpRequest getReq = HttpRequest.newBuilder().uri(URI.create(url("/invoices/1")))
                .header("Authorization", "Bearer " + token)
                .GET().build();
        HttpResponse<String> getResp = httpClient.send(getReq, HttpResponse.BodyHandlers.ofString());
        assertThat(getResp.statusCode()).isEqualTo(200);
        assertThat(getResp.body()).isEqualTo("invoice-1");

        HttpRequest delReq = HttpRequest.newBuilder().uri(URI.create(url("/invoices/1")))
                .header("Authorization", "Bearer " + token)
                .DELETE().build();
        HttpResponse<String> delResp = httpClient.send(delReq, HttpResponse.BodyHandlers.ofString());
        assertThat(delResp.statusCode()).isEqualTo(403);
        assertThat(delResp.body()).contains("\"code\":\"forbidden\"");
    }

    @Test
    void userWithInvoiceDeleteAllowedDeleteInvoice() throws Exception {
        UUID roleDel = UUID.randomUUID();
        server.rolePermissions.put(roleDel, List.of("invoice:delete"));

        String token = server.tokens().roleIds(roleDel).build();

        HttpRequest delReq = HttpRequest.newBuilder().uri(URI.create(url("/invoices/1")))
                .header("Authorization", "Bearer " + token)
                .DELETE().build();
        HttpResponse<String> delResp = httpClient.send(delReq, HttpResponse.BodyHandlers.ofString());
        assertThat(delResp.statusCode()).isEqualTo(204);
    }

    @Test
    void patternConflictResolution() throws Exception {
        UUID roleRead = UUID.randomUUID();
        server.rolePermissions.put(roleRead, List.of("invoice:read"));

        String token = server.tokens().roleIds(roleRead).build();

        HttpRequest exportReq = HttpRequest.newBuilder().uri(URI.create(url("/invoices/export")))
                .header("Authorization", "Bearer " + token)
                .GET().build();
        HttpResponse<String> exportResp = httpClient.send(exportReq, HttpResponse.BodyHandlers.ofString());
        assertThat(exportResp.statusCode()).isEqualTo(403);

        HttpRequest getReq = HttpRequest.newBuilder().uri(URI.create(url("/invoices/123")))
                .header("Authorization", "Bearer " + token)
                .GET().build();
        HttpResponse<String> getResp = httpClient.send(getReq, HttpResponse.BodyHandlers.ofString());
        assertThat(getResp.statusCode()).isEqualTo(200);
    }

    @Test
    void authenticatedOnlyEndpointMeDoesNotQueryPermissions() throws Exception {
        int initialRoleCalls = server.rolePermissionCalls.get();
        UUID tenantId = UUID.randomUUID();
        String token = server.tokens().tenantId(tenantId).build();

        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url("/me")))
                .header("Authorization", "Bearer " + token)
                .GET().build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(resp.statusCode()).isEqualTo(200);
        assertThat(resp.body()).isEqualTo(tenantId.toString());
        assertThat(server.rolePermissionCalls.get()).isEqualTo(initialRoleCalls);
    }

    @Test
    void plainEndpointRequiresTokenWithoutSpecificPermission() throws Exception {
        HttpRequest unauth = HttpRequest.newBuilder().uri(URI.create(url("/plain"))).GET().build();
        assertThat(httpClient.send(unauth, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(401);

        String token = server.tokens().build();
        HttpRequest auth = HttpRequest.newBuilder().uri(URI.create(url("/plain")))
                .header("Authorization", "Bearer " + token).GET().build();
        HttpResponse<String> resp = httpClient.send(auth, HttpResponse.BodyHandlers.ofString());
        assertThat(resp.statusCode()).isEqualTo(200);
        assertThat(resp.body()).isEqualTo("plain");
    }

    @Test
    void publicPingEndpointPermitsAnonymous() throws Exception {
        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url("/public/ping"))).GET().build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(resp.statusCode()).isEqualTo(200);
        assertThat(resp.body()).isEqualTo("pong");
    }

    @Test
    void server503OnNewRoleReturns503AuthvaneUnavailable() throws Exception {
        server.rolePermissionStatus = 503;
        try {
            UUID newRole = UUID.randomUUID();
            String token = server.tokens().roleIds(newRole).build();

            HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url("/invoices/1")))
                    .header("Authorization", "Bearer " + token)
                    .GET().build();
            HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());

            assertThat(resp.statusCode()).isEqualTo(503);
            assertThat(resp.body()).contains("\"code\":\"authvane_unavailable\"");
        } finally {
            server.rolePermissionStatus = 200;
        }
    }

    @Test
    void tokenWithDifferentIssuerRejected() throws Exception {
        String token = server.tokens().issuer("https://foreign-issuer.com").build();
        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url("/invoices/1")))
                .header("Authorization", "Bearer " + token)
                .GET().build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(resp.statusCode()).isEqualTo(401);
    }

    @Test
    void startupSynchronizationHappened() throws Exception {
        boolean completed = startupSyncLatch.await(10, TimeUnit.SECONDS);
        assertThat(completed).isTrue();
        assertThat(server.receivedSyncBodies).isNotEmpty();
        String syncBody = server.receivedSyncBodies.get(0);
        assertThat(syncBody).contains("invoice:read")
                .contains("invoice:export")
                .contains("invoice:delete")
                .contains("Invoices")
                .contains("/invoices/export");
    }

    @Test
    void unknownPathReturns404WithValidToken() throws Exception {
        String token = server.tokens().build();
        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url("/unknown")))
                .header("Authorization", "Bearer " + token)
                .GET().build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());

        assertThat(resp.statusCode()).isEqualTo(404);
    }
}
