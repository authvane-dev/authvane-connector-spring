package com.company.brehon.sample.invoice;

import java.math.BigDecimal;
import java.util.UUID;

public record Invoice(
        UUID id,
        UUID tenantId,
        String number,
        BigDecimal amount,
        boolean approved,
        UUID createdBy) {}
