package com.authvane.spring.connector.sync;

import com.authvane.spring.connector.catalog.PermissionCatalog;
import com.authvane.spring.connector.catalog.PermissionCatalogHolder;
import com.authvane.spring.connector.catalog.PermissionDefinition;
import com.authvane.spring.connector.client.PermissionSyncEndpoint;
import com.authvane.spring.connector.client.PermissionSyncItem;
import com.authvane.spring.connector.client.PermissionSyncRequest;
import com.authvane.spring.connector.client.PermissionSyncResponse;
import com.authvane.spring.connector.client.AuthvaneClientException;
import com.authvane.spring.connector.client.AuthvaneServiceClient;
import com.authvane.spring.connector.config.AuthvaneConnectorProperties;
import java.time.Duration;
import java.util.Comparator;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.concurrent.atomic.AtomicReference;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.DisposableBean;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.ApplicationListener;

public class PermissionSyncRunner implements ApplicationListener<ApplicationReadyEvent>, DisposableBean {

    public enum Status { PENDING, SYNCED, FAILED }

    public enum Outcome { SYNCED, RETRY, FAILED }

    private static final Logger log = LoggerFactory.getLogger(PermissionSyncRunner.class);

    private final PermissionCatalogHolder catalogHolder;
    private final AuthvaneServiceClient client;
    private final Duration initialBackoff;
    private final Duration maxBackoff;
    private final ScheduledExecutorService executor;
    private final AtomicBoolean started = new AtomicBoolean();
    private final AtomicInteger attempts = new AtomicInteger();
    private final AtomicReference<Status> status = new AtomicReference<>(Status.PENDING);

    public PermissionSyncRunner(
            PermissionCatalogHolder catalogHolder,
            AuthvaneServiceClient client,
            AuthvaneConnectorProperties.PermissionSync settings) {
        this.catalogHolder = catalogHolder;
        this.client = client;
        this.initialBackoff = settings.initialBackoff();
        this.maxBackoff = settings.maxBackoff();
        this.executor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "authvane-permission-sync");
            thread.setDaemon(true);
            return thread;
        });
    }

    @Override
    public void onApplicationEvent(ApplicationReadyEvent event) {
        if (started.compareAndSet(false, true)) {
            executor.execute(this::runAttempt);
        }
    }

    public Status status() {
        return status.get();
    }

    private void runAttempt() {
        if (attemptOnce() == Outcome.RETRY) {
            Duration delay = backoff(attempts.get());
            log.warn("Retrying Authvane permission synchronization in {} seconds", delay.toSeconds());
            executor.schedule(this::runAttempt, delay.toMillis(), TimeUnit.MILLISECONDS);
        }
    }

    public Outcome attemptOnce() {
        int attempt = attempts.incrementAndGet();
        PermissionSyncRequest request = toRequest(catalogHolder.catalog());
        try {
            PermissionSyncResponse response = client.syncPermissions(request);
            status.set(Status.SYNCED);
            log.info("Synchronized {} permissions with Authvane (created={}, updated={}, deprecated={})",
                    request.permissions().size(), response.created(), response.updated(), response.deprecated());
            return Outcome.SYNCED;
        } catch (AuthvaneClientException e) {
            if (e.isRetryable()) {
                log.warn("Authvane permission synchronization attempt {} failed: {}", attempt, e.getMessage());
                return Outcome.RETRY;
            }
            status.set(Status.FAILED);
            log.error("Authvane rejected the permission synchronization with status {}: {}. "
                    + "It will not be retried until the service restarts.", e.status(), e.responseBody());
            return Outcome.FAILED;
        } catch (RuntimeException e) {
            log.error("Authvane permission synchronization attempt {} failed unexpectedly", attempt, e);
            return Outcome.RETRY;
        }
    }

    public Duration backoff(int attempt) {
        int exponent = Math.min(Math.max(attempt - 1, 0), 20);
        Duration delay = initialBackoff.multipliedBy(1L << exponent);
        return delay.compareTo(maxBackoff) > 0 ? maxBackoff : delay;
    }

    public static PermissionSyncRequest toRequest(PermissionCatalog catalog) {
        List<PermissionSyncItem> items = catalog.permissions().stream()
                .sorted(Comparator.comparing(PermissionDefinition::name))
                .map(definition -> new PermissionSyncItem(
                        definition.name(),
                        definition.group(),
                        definition.description(),
                        definition.endpoints().stream()
                                .sorted()
                                .map(endpoint -> new PermissionSyncEndpoint(endpoint.method(), endpoint.path()))
                                .toList()))
                .toList();
        return new PermissionSyncRequest(items);
    }

    @Override
    public void destroy() {
        executor.shutdownNow();
    }
}
