package com.authvane.spring.connector.integration.unenforced;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.authvane.spring.connector.support.FakeAuthvaneServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;

class UnenforcedChainTest {

    private static FakeAuthvaneServer server;

    @BeforeAll
    static void setUpAll() {
        server = FakeAuthvaneServer.start();
    }

    @AfterAll
    static void tearDownAll() {
        server.close();
    }

    @Test
    void applicationFailsToStartWhenAppPermissionExistsWithoutAuthvaneSecurityConfigurer() {
        SpringApplicationBuilder builder = new SpringApplicationBuilder(UnenforcedTestApplication.class)
                .properties(
                        "server.port=0",
                        "authvane.connector.base-url=" + server.baseUrl(),
                        "authvane.connector.app-slug=" + FakeAuthvaneServer.APP_SLUG,
                        "authvane.connector.client-id=" + FakeAuthvaneServer.CLIENT_ID,
                        "authvane.connector.client-secret=" + FakeAuthvaneServer.CLIENT_SECRET
                );

        assertThatThrownBy(builder::run)
                .satisfies(t -> {
                    Throwable cause = t;
                    boolean found = false;
                    while (cause != null) {
                        if (cause instanceof IllegalStateException && cause.getMessage() != null
                                && cause.getMessage().contains("Endpoints are annotated with @AppPermission")) {
                            found = true;
                            break;
                        }
                        cause = cause.getCause();
                    }
                    org.assertj.core.api.Assertions.assertThat(found)
                            .withFailMessage("Expected IllegalStateException with enforcement guard message but got: %s", t)
                            .isTrue();
                });
    }
}
