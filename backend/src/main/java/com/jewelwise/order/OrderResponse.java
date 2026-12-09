package com.jewelwise.order;

import java.math.BigDecimal;
import java.util.List;

public record OrderResponse(
        String orderId,
        String idempotencyKey,
        String customerName,
        String email,
        String phone,
        String deliveryAddress,
        String city,
        String state,
        String pincode,
        BigDecimal subtotal,
        BigDecimal deliveryFee,
        BigDecimal totalAmount,
        String currency,
        String orderStatus,
        String paymentMethod,
        String paymentStatus,
        String paymentReference,
        String paymentNote,
        boolean simulatedDemo,
        boolean idempotentReplay,
        String createdAt,
        List<OrderItemResponse> items,
        List<PaymentRecordResponse> paymentHistory
) {}
