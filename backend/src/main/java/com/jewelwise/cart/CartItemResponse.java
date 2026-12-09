package com.jewelwise.cart;

import java.math.BigDecimal;

public record CartItemResponse(
        String productId,
        String productName,
        String category,
        String finish,
        BigDecimal unitPrice,
        String currency,
        int quantity,
        BigDecimal lineTotal,
        String imageUrl,
        boolean available
) {}
