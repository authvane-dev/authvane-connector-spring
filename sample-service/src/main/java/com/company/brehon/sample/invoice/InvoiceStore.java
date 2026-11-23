package com.company.brehon.sample.invoice;

import com.company.brehon.connector.annotation.DeclaredPermission;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.stereotype.Component;

@Component
@DeclaredPermission(
        name = "invoice:approve-large",
        group = "Invoices",
        description = "Approve invoices above 10,000")
public class InvoiceStore {

    private final Map<UUID, Map<UUID, Invoice>> store = new ConcurrentHashMap<>();

    private Map<UUID, Invoice> tenantMap(UUID tenantId) {
        return store.computeIfAbsent(tenantId, k -> new ConcurrentHashMap<>());
    }

    public List<Invoice> list(UUID tenantId) {
        return new ArrayList<>(tenantMap(tenantId).values());
    }

    public Optional<Invoice> find(UUID tenantId, UUID id) {
        return Optional.ofNullable(tenantMap(tenantId).get(id));
    }

    public Invoice create(UUID tenantId, UUID userId, CreateInvoiceRequest request) {
        UUID id = UUID.randomUUID();
        Invoice invoice = new Invoice(id, tenantId, request.number(), request.amount(), false, userId);
        tenantMap(tenantId).put(id, invoice);
        return invoice;
    }

    public boolean delete(UUID tenantId, UUID id) {
        return tenantMap(tenantId).remove(id) != null;
    }

    public Optional<Invoice> approve(UUID tenantId, UUID id) {
        Map<UUID, Invoice> map = tenantMap(tenantId);
        Invoice existing = map.get(id);
        if (existing == null) {
            return Optional.empty();
        }
        Invoice approved = new Invoice(
                existing.id(),
                existing.tenantId(),
                existing.number(),
                existing.amount(),
                true,
                existing.createdBy()
        );
        map.put(id, approved);
        return Optional.of(approved);
    }
}
