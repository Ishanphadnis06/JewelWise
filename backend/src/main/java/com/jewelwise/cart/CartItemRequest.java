package com.jewelwise.cart;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record CartItemRequest(
        @NotBlank(message = "Cart token is required.")
        String cartToken,
        @NotBlank(message = "Product ID is required.")
        String productId,
        @Min(value = 1, message = "Quantity must be at least 1.")
        @Max(value = 20, message = "Maximum quantity per item is 20.")
        int quantity
) {}
