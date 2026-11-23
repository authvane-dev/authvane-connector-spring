package com.company.brehon.sample.report;

import com.company.brehon.connector.annotation.AppPermission;
import com.company.brehon.connector.security.BrehonPrincipal;
import com.company.brehon.sample.invoice.Invoice;
import com.company.brehon.sample.invoice.InvoiceStore;
import java.math.BigDecimal;
import java.util.List;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/reports")
@AppPermission(value = "report:read", group = "Reports", description = "View reports")
public class ReportController {

    private final InvoiceStore store;

    public ReportController(InvoiceStore store) {
        this.store = store;
    }

    public record ReportSummary(int count, BigDecimal totalAmount) {}

    @GetMapping("/summary")
    public ReportSummary summary(@AuthenticationPrincipal BrehonPrincipal principal) {
        List<Invoice> invoices = store.list(principal.tenantId());
        BigDecimal total = invoices.stream()
                .map(Invoice::amount)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
        return new ReportSummary(invoices.size(), total);
    }
}
