package com.company.uaa.connector.integration.unenforced;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.uaa.connector.support.FakeUaaServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;

class UnenforcedChainTest {

    private static FakeUaaServer server;

    @BeforeAll
    static void setUpAll() {
        server = FakeUaaServer.start();
    }

    @AfterAll
    static void tearDownAll() {
        server.close();
    }

    @Test
    void applicationFailsToStartWhenAppPermissionExistsWithoutUaaSecurityConfigurer() {
        SpringApplicationBuilder builder = new SpringApplicationBuilder(UnenforcedTestApplication.class)
                .properties(
                        "server.port=0",
                        "uaa.connector.base-url=" + server.baseUrl(),
                        "uaa.connector.app-slug=" + FakeUaaServer.APP_SLUG,
                        "uaa.connector.client-id=" + FakeUaaServer.CLIENT_ID,
                        "uaa.connector.client-secret=" + FakeUaaServer.CLIENT_SECRET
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
