package com.jewelwise.order;

import java.math.BigDecimal;

public record PaymentRecordResponse(
        String paymentId,
        String paymentMethod,
        String outcome,
        BigDecimal amount,
        String currency,
        String statusMessage,
        boolean simulated,
        String createdAt
) {}
