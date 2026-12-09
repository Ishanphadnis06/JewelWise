package com.jewelwise.order;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record OrderItemRequest(
        @NotBlank(message = "Product ID is required.")
        String productId,
        @Min(value = 1, message = "Quantity must be at least 1.")
        @Max(value = 20, message = "Quantity cannot exceed 20.")
        int quantity
) {}
