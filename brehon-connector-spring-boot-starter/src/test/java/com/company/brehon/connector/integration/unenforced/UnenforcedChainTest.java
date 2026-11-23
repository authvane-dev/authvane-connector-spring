package com.company.brehon.connector.integration.unenforced;

import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.company.brehon.connector.support.FakeBrehonServer;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.builder.SpringApplicationBuilder;

class UnenforcedChainTest {

    private static FakeBrehonServer server;

    @BeforeAll
    static void setUpAll() {
        server = FakeBrehonServer.start();
    }

    @AfterAll
    static void tearDownAll() {
        server.close();
    }

    @Test
    void applicationFailsToStartWhenAppPermissionExistsWithoutBrehonSecurityConfigurer() {
        SpringApplicationBuilder builder = new SpringApplicationBuilder(UnenforcedTestApplication.class)
                .properties(
                        "server.port=0",
                        "brehon.connector.base-url=" + server.baseUrl(),
                        "brehon.connector.app-slug=" + FakeBrehonServer.APP_SLUG,
                        "brehon.connector.client-id=" + FakeBrehonServer.CLIENT_ID,
                        "brehon.connector.client-secret=" + FakeBrehonServer.CLIENT_SECRET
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
