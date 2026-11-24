package com.authvane.spring.connector.integration.customchain;

import static org.assertj.core.api.Assertions.assertThat;

import com.authvane.spring.connector.support.FakeAuthvaneServer;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

@SpringBootTest(classes = CustomChainTestApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
class CustomChainIntegrationTest {

    private static FakeAuthvaneServer server;

    @LocalServerPort
    private int port;

    @Autowired
    private ApplicationContext applicationContext;

    private final HttpClient httpClient = HttpClient.newBuilder()
            .connectTimeout(Duration.ofSeconds(2))
            .build();

    @BeforeAll
    static void setUpAll() {
        server = FakeAuthvaneServer.start();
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
    }

    private String url(String path) {
        return "http://127.0.0.1:" + port + path;
    }

    @Test
    void customPublicPermitsWithoutToken() throws Exception {
        HttpRequest req = HttpRequest.newBuilder().uri(URI.create(url("/custom-public"))).GET().build();
        HttpResponse<String> resp = httpClient.send(req, HttpResponse.BodyHandlers.ofString());
        assertThat(resp.statusCode()).isEqualTo(200);
        assertThat(resp.body()).isEqualTo("public-ok");
    }

    @Test
    void securedRequiresReportReadPermission() throws Exception {
        UUID roleWithout = UUID.randomUUID();
        server.rolePermissions.put(roleWithout, List.of("other:perm"));
        String tokenWithout = server.tokens().roleIds(roleWithout).build();

        HttpRequest reqWithout = HttpRequest.newBuilder().uri(URI.create(url("/secured")))
                .header("Authorization", "Bearer " + tokenWithout).GET().build();
        assertThat(httpClient.send(reqWithout, HttpResponse.BodyHandlers.ofString()).statusCode()).isEqualTo(403);

        UUID roleWith = UUID.randomUUID();
        server.rolePermissions.put(roleWith, List.of("report:read"));
        String tokenWith = server.tokens().roleIds(roleWith).build();

        HttpRequest reqWith = HttpRequest.newBuilder().uri(URI.create(url("/secured")))
                .header("Authorization", "Bearer " + tokenWith).GET().build();
        HttpResponse<String> respWith = httpClient.send(reqWith, HttpResponse.BodyHandlers.ofString());
        assertThat(respWith.statusCode()).isEqualTo(200);
        assertThat(respWith.body()).isEqualTo("secured-ok");
    }

    @Test
    void defaultFilterChainBeanNotPresentInContext() {
        assertThat(applicationContext.containsBean("authvaneSecurityFilterChain")).isFalse();
        assertThat(applicationContext.getBean(SecurityFilterChain.class)).isNotNull();
    }
}
