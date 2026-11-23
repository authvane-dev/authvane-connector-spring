package com.company.brehon.sample.invoice;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.math.BigDecimal;

public record CreateInvoiceRequest(
        @NotBlank String number,
        @NotNull @Positive BigDecimal amount) {}
