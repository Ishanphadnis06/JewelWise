package com.jewelwise.order;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;

public record CreateOrderRequest(
        @NotBlank(message = "Idempotency key is required.")
        @Size(max = 64)
        String idempotencyKey,

        String cartToken,

        @NotBlank(message = "Full name is required.")
        @Size(min = 2, max = 120, message = "Full name must be between 2 and 120 characters.")
        String customerName,

        @NotBlank(message = "Email address is required.")
        @Email(message = "Please enter a valid email address.")
        @Size(max = 160)
        String email,

        @NotBlank(message = "Phone number is required.")
        @Pattern(regexp = "^[0-9]{10}$", message = "Phone number must be exactly 10 digits.")
        String phone,

        @NotBlank(message = "Delivery address is required.")
        @Size(min = 5, max = 500, message = "Please enter a complete delivery address.")
        String deliveryAddress,

        @NotBlank(message = "City is required.")
        @Size(min = 2, max = 80, message = "Please enter a valid city.")
        String city,

        @NotBlank(message = "State is required.")
        @Size(min = 2, max = 80, message = "Please enter a valid state.")
        String state,

        @NotBlank(message = "PIN code is required.")
        @Pattern(regexp = "^[0-9]{6}$", message = "PIN code must be exactly 6 digits.")
        String pincode,

        @NotBlank(message = "Payment method is required.")
        String paymentMethod,

        @Valid
        List<OrderItemRequest> items
) {}
