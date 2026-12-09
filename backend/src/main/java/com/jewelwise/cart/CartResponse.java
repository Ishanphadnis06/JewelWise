package com.jewelwise.cart;

import java.math.BigDecimal;
import java.util.List;

public record CartResponse(
        String cartToken,
        List<CartItemResponse> items,
        List<CartItemResponse> unavailableItems,
        int totalItemCount,
        BigDecimal subtotal,
        BigDecimal deliveryFee,
        BigDecimal freeDeliveryThreshold,
        BigDecimal totalAmount,
        String currency
) {}
