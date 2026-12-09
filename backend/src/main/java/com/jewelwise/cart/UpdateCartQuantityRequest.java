package com.jewelwise.cart;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record UpdateCartQuantityRequest(
        @NotBlank(message = "Cart token is required.")
        String cartToken,
        @Min(value = 0, message = "Quantity cannot be negative.")
        @Max(value = 20, message = "Maximum quantity per item is 20.")
        int quantity
) {}
