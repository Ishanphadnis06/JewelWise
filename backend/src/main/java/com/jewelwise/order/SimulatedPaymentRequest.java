package com.jewelwise.order;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;

public record SimulatedPaymentRequest(
        @NotBlank(message = "Payment outcome is required.")
        @Pattern(regexp = "^(SUCCESS|FAILED|CANCELLED)$", message = "Outcome must be SUCCESS, FAILED, or CANCELLED.")
        String outcome,
        String paymentMethod,
        String note
) {}
