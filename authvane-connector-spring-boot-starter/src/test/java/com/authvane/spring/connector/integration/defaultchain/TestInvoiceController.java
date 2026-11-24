package com.authvane.spring.connector.integration.defaultchain;

import com.authvane.spring.connector.annotation.AppPermission;
import com.authvane.spring.connector.annotation.AuthenticatedOnly;
import com.authvane.spring.connector.annotation.PermissionGroup;
import com.authvane.spring.connector.security.AuthvanePrincipal;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
@PermissionGroup("Invoices")
public class TestInvoiceController {

    @GetMapping("/invoices/{id}")
    @AppPermission("invoice:read")
    public String getInvoice(@PathVariable("id") String id) {
        return "invoice-" + id;
    }

    @GetMapping("/invoices/export")
    @AppPermission("invoice:export")
    public String exportInvoices() {
        return "export-data";
    }

    @DeleteMapping("/invoices/{id}")
    @AppPermission("invoice:delete")
    public ResponseEntity<Void> deleteInvoice(@PathVariable("id") String id) {
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    @AuthenticatedOnly
    public String me(@AuthenticationPrincipal AuthvanePrincipal principal) {
        return principal.tenantId().toString();
    }

    @GetMapping("/public/ping")
    public String ping() {
        return "pong";
    }

    @GetMapping("/plain")
    public String plain() {
        return "plain";
    }
}
