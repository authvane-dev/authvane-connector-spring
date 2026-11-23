package com.company.brehon.sample.invoice;

import com.company.brehon.connector.annotation.AppPermission;
import com.company.brehon.connector.annotation.PermissionGroup;
import com.company.brehon.connector.permission.BrehonPermissions;
import com.company.brehon.connector.security.BrehonPrincipal;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/invoices")
@PermissionGroup("Invoices")
public class InvoiceController {

    private static final BigDecimal LARGE_AMOUNT_THRESHOLD = new BigDecimal("10000");

    private final InvoiceStore store;
    private final BrehonPermissions brehonPermissions;

    public InvoiceController(InvoiceStore store, BrehonPermissions brehonPermissions) {
        this.store = store;
        this.brehonPermissions = brehonPermissions;
    }

    @GetMapping
    @AppPermission(value = "invoice:read", description = "List and view invoices")
    public List<Invoice> list(@AuthenticationPrincipal BrehonPrincipal principal) {
        return store.list(principal.tenantId());
    }

    @GetMapping("/{id}")
    @AppPermission("invoice:read")
    public ResponseEntity<Invoice> get(@PathVariable("id") UUID id, @AuthenticationPrincipal BrehonPrincipal principal) {
        return store.find(principal.tenantId(), id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    @GetMapping(value = "/export", produces = "text/csv")
    @AppPermission(value = "invoice:export", description = "Export invoices as CSV")
    public String export(@AuthenticationPrincipal BrehonPrincipal principal) {
        List<Invoice> invoices = store.list(principal.tenantId());
        StringBuilder csv = new StringBuilder("id,number,amount,approved\n");
        for (Invoice inv : invoices) {
            csv.append(inv.id()).append(",")
                    .append(inv.number()).append(",")
                    .append(inv.amount()).append(",")
                    .append(inv.approved()).append("\n");
        }
        return csv.toString();
    }

    @PostMapping
    @AppPermission(value = "invoice:create", description = "Create invoices")
    public ResponseEntity<Invoice> create(
            @Valid @RequestBody CreateInvoiceRequest request, @AuthenticationPrincipal BrehonPrincipal principal) {
        Invoice invoice = store.create(principal.tenantId(), principal.userId(), request);
        return ResponseEntity.status(HttpStatus.CREATED).body(invoice);
    }

    @DeleteMapping("/{id}")
    @AppPermission(value = "invoice:delete", description = "Delete invoices")
    public ResponseEntity<Void> delete(@PathVariable("id") UUID id, @AuthenticationPrincipal BrehonPrincipal principal) {
        boolean deleted = store.delete(principal.tenantId(), id);
        return deleted ? ResponseEntity.noContent().build() : ResponseEntity.notFound().build();
    }

    @PostMapping("/{id}/approve")
    @AppPermission(value = "invoice:approve", description = "Approve invoices")
    public ResponseEntity<Invoice> approve(@PathVariable("id") UUID id, @AuthenticationPrincipal BrehonPrincipal principal) {
        Optional<Invoice> existing = store.find(principal.tenantId(), id);
        if (existing.isEmpty()) {
            return ResponseEntity.notFound().build();
        }
        if (existing.get().amount().compareTo(LARGE_AMOUNT_THRESHOLD) > 0) {
            brehonPermissions.require("invoice:approve-large");
        }
        return store.approve(principal.tenantId(), id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }
}
