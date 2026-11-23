package com.company.uaa.connector.sync;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.company.uaa.connector.catalog.EndpointRef;
import com.company.uaa.connector.catalog.PermissionCatalog;
import com.company.uaa.connector.catalog.PermissionCatalogHolder;
import com.company.uaa.connector.catalog.PermissionDefinition;
import com.company.uaa.connector.client.PermissionSyncEndpoint;
import com.company.uaa.connector.client.PermissionSyncItem;
import com.company.uaa.connector.client.PermissionSyncRequest;
import com.company.uaa.connector.client.UaaServiceClient;
import com.company.uaa.connector.config.UaaConnectorAutoConfiguration;
import com.company.uaa.connector.config.UaaConnectorProperties;
import com.company.uaa.connector.support.FakeUaaServer;
import java.net.URI;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.event.ApplicationReadyEvent;

class PermissionSyncRunnerTest {

    private static FakeUaaServer server;
    private static UaaServiceClient client;
    private static UaaConnectorProperties.PermissionSync syncSettings;

    @BeforeAll
    static void setUpAll() {
        server = FakeUaaServer.start();
        UaaConnectorProperties properties = new UaaConnectorProperties(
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
        syncSettings = properties.permissionSync();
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

    private PermissionCatalogHolder mockCatalogHolder(PermissionCatalog catalog) {
        PermissionCatalogHolder holder = mock(PermissionCatalogHolder.class);
        when(holder.catalog()).thenReturn(catalog);
        return holder;
    }

    @Test
    void attemptOnceSuccess() {
        PermissionCatalog catalog = new PermissionCatalog(
                List.of(new PermissionDefinition("invoice:view", "Invoices", "Desc", List.of())),
                Map.of(),
                List.of()
        );
        PermissionSyncRunner runner = new PermissionSyncRunner(mockCatalogHolder(catalog), client, syncSettings);

        PermissionSyncRunner.Outcome outcome = runner.attemptOnce();

        assertThat(outcome).isEqualTo(PermissionSyncRunner.Outcome.SYNCED);
        assertThat(runner.status()).isEqualTo(PermissionSyncRunner.Status.SYNCED);
        assertThat(server.receivedSyncBodies).hasSize(1);
        assertThat(server.receivedSyncBodies.get(0)).contains("invoice:view");
        runner.destroy();
    }

    @Test
    void attemptOnce503Retryable() {
        server.syncStatus = 503;
        PermissionCatalog catalog = new PermissionCatalog(
                List.of(new PermissionDefinition("invoice:view", "Invoices", "Desc", List.of())),
                Map.of(),
                List.of()
        );
        PermissionSyncRunner runner = new PermissionSyncRunner(mockCatalogHolder(catalog), client, syncSettings);

        PermissionSyncRunner.Outcome outcome = runner.attemptOnce();

        assertThat(outcome).isEqualTo(PermissionSyncRunner.Outcome.RETRY);
        assertThat(runner.status()).isEqualTo(PermissionSyncRunner.Status.PENDING);
        runner.destroy();
    }

    @Test
    void attemptOnce409FailedNonRetryable() {
        server.syncStatus = 409;
        server.syncErrorBody = "{\"code\":\"permission_owned_by_other_client\"}";
        PermissionCatalog catalog = new PermissionCatalog(
                List.of(new PermissionDefinition("invoice:view", "Invoices", "Desc", List.of())),
                Map.of(),
                List.of()
        );
        PermissionSyncRunner runner = new PermissionSyncRunner(mockCatalogHolder(catalog), client, syncSettings);

        PermissionSyncRunner.Outcome outcome = runner.attemptOnce();

        assertThat(outcome).isEqualTo(PermissionSyncRunner.Outcome.FAILED);
        assertThat(runner.status()).isEqualTo(PermissionSyncRunner.Status.FAILED);
        runner.destroy();
    }

    @Test
    void attemptOnceUnreachablePortResultsInRetry() {
        FakeUaaServer temp = FakeUaaServer.start();
        String tempUrl = temp.baseUrl();
        temp.close();

        UaaConnectorProperties unreachProps = new UaaConnectorProperties(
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
        UaaServiceClient unreachClient = new UaaServiceClient(unreachProps, UaaConnectorAutoConfiguration.uaaRequestFactory(unreachProps));

        PermissionCatalog catalog = new PermissionCatalog(List.of(), Map.of(), List.of());
        PermissionSyncRunner runner = new PermissionSyncRunner(mockCatalogHolder(catalog), unreachClient, syncSettings);

        PermissionSyncRunner.Outcome outcome = runner.attemptOnce();

        assertThat(outcome).isEqualTo(PermissionSyncRunner.Outcome.RETRY);
        assertThat(runner.status()).isEqualTo(PermissionSyncRunner.Status.PENDING);
        runner.destroy();
    }

    @Test
    void backoffCalculation() {
        PermissionSyncRunner runner = new PermissionSyncRunner(
                mockCatalogHolder(PermissionCatalog.empty()), client, syncSettings);

        assertThat(runner.backoff(1)).isEqualTo(Duration.ofSeconds(2));
        assertThat(runner.backoff(2)).isEqualTo(Duration.ofSeconds(4));
        assertThat(runner.backoff(8)).isEqualTo(Duration.ofSeconds(256));
        assertThat(runner.backoff(9)).isEqualTo(Duration.ofMinutes(5));
        assertThat(runner.backoff(50)).isEqualTo(Duration.ofMinutes(5));

        runner.destroy();
    }

    @Test
    void toRequestSortsPermissionNamesAndEndpoints() {
        PermissionDefinition pInvoiceRead = new PermissionDefinition("invoice:read", "Invoices", "Read",
                List.of(new EndpointRef("POST", "/invoices/search"), new EndpointRef("GET", "/invoices")));
        PermissionDefinition pInvoiceCreate = new PermissionDefinition("invoice:create", "Invoices", "Create", List.of());
        PermissionDefinition pAuditRead = new PermissionDefinition("audit:read", "Audit", "Read", List.of());

        PermissionCatalog catalog = new PermissionCatalog(
                List.of(pInvoiceRead, pInvoiceCreate, pAuditRead), Map.of(), List.of());

        PermissionSyncRequest request = PermissionSyncRunner.toRequest(catalog);

        assertThat(request.permissions()).extracting(PermissionSyncItem::name)
                .containsExactly("audit:read", "invoice:create", "invoice:read");

        PermissionSyncItem invoiceReadItem = request.permissions().get(2);
        assertThat(invoiceReadItem.endpoints()).containsExactly(
                new PermissionSyncEndpoint("GET", "/invoices"),
                new PermissionSyncEndpoint("POST", "/invoices/search")
        );
    }

    @Test
    void emptyCatalogProducesEmptyListAndSendsRequest() {
        PermissionCatalog emptyCatalog = PermissionCatalog.empty();
        PermissionSyncRequest request = PermissionSyncRunner.toRequest(emptyCatalog);
        assertThat(request.permissions()).isEmpty();

        PermissionSyncRunner runner = new PermissionSyncRunner(mockCatalogHolder(emptyCatalog), client, syncSettings);
        PermissionSyncRunner.Outcome outcome = runner.attemptOnce();

        assertThat(outcome).isEqualTo(PermissionSyncRunner.Outcome.SYNCED);
        assertThat(server.receivedSyncBodies).hasSize(1);
        runner.destroy();
    }

    @Test
    void onApplicationEventCalledTwiceTriggersOnlyOneSync() throws InterruptedException {
        PermissionCatalog catalog = new PermissionCatalog(
                List.of(new PermissionDefinition("test:perm", "Test", null, List.of())),
                Map.of(),
                List.of()
        );
        PermissionSyncRunner runner = new PermissionSyncRunner(mockCatalogHolder(catalog), client, syncSettings);
        CountDownLatch latch = server.expectSyncCalls(1);

        ApplicationReadyEvent event = mock(ApplicationReadyEvent.class);
        runner.onApplicationEvent(event);
        runner.onApplicationEvent(event);

        boolean completed = latch.await(10, TimeUnit.SECONDS);
        assertThat(completed).isTrue();
        assertThat(server.syncCalls.get()).isEqualTo(1);

        runner.destroy();
    }
}
