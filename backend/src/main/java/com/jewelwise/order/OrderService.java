package com.jewelwise.order;

import com.jewelwise.auth.AuthContext;
import com.jewelwise.auth.AuthenticatedUser;
import com.jewelwise.auth.ForbiddenException;
import com.jewelwise.auth.UnauthorizedException;
import com.jewelwise.cart.CartItemResponse;
import com.jewelwise.cart.CartRepository;
import com.jewelwise.cart.CartResponse;
import com.jewelwise.notification.NotificationService;
import com.jewelwise.product.ProductRepository;
import com.jewelwise.product.ProductResponse;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.util.*;

@Service
public class OrderService {

    private static final Set<String> ALLOWED_PAYMENT_METHODS = Set.of(
            "SIMULATED_UPI",
            "SIMULATED_CARD",
            "SIMULATED_NETBANKING",
            "SIMULATED_COD"
    );

    public static final List<String> ALLOWED_ORDER_STATUSES = List.of(
            "PENDING_PAYMENT",
            "PAYMENT_FAILED",
            "CONFIRMED",
            "PROCESSING",
            "PACKED",
            "SHIPPED",
            "OUT_FOR_DELIVERY",
            "DELIVERED",
            "CANCELLED"
    );

    private static final Set<String> STOCK_RESERVED_STATUSES = Set.of(
            "CONFIRMED", "PROCESSING", "PACKED", "SHIPPED", "OUT_FOR_DELIVERY", "DELIVERED"
    );

    private final JdbcTemplate jdbc;
    private final CartRepository cartRepository;
    private final ProductRepository productRepository;
    private final NotificationService notificationService;

    @Autowired
    public OrderService(
            JdbcTemplate jdbc,
            CartRepository cartRepository,
            ProductRepository productRepository,
            NotificationService notificationService
    ) {
        this.jdbc = jdbc;
        this.cartRepository = cartRepository;
        this.productRepository = productRepository;
        this.notificationService = notificationService;
    }

    public OrderService(JdbcTemplate jdbc, CartRepository cartRepository, ProductRepository productRepository) {
        this(jdbc, cartRepository, productRepository, new NotificationService(jdbc));
    }

    private String normalizePaymentMethod(String raw) {
        String upper = raw == null ? "" : raw.trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_PAYMENT_METHODS.contains(upper)) {
            throw new IllegalArgumentException(
                    "Unsupported payment method. Please select SIMULATED_UPI, SIMULATED_CARD, SIMULATED_NETBANKING, or SIMULATED_COD."
            );
        }
        return upper;
    }

    @Transactional
    public OrderResponse createOrder(CreateOrderRequest req) {
        AuthenticatedUser caller = AuthContext.getCurrentUser();
        Long callerUserId = caller != null ? caller.userId() : null;

        String idempotencyKey = req.idempotencyKey().trim();
        Optional<OrderResponse> existing = findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            OrderResponse prev = existing.get();
            enforceOrderReadAccess(prev, caller);
            return new OrderResponse(
                    prev.orderId(), prev.idempotencyKey(), prev.customerName(), prev.email(),
                    prev.phone(), prev.deliveryAddress(), prev.city(), prev.state(), prev.pincode(),
                    prev.subtotal(), prev.deliveryFee(), prev.totalAmount(), prev.currency(),
                    prev.orderStatus(), prev.paymentMethod(), prev.paymentStatus(),
                    prev.paymentReference(), prev.paymentNote(), prev.simulatedDemo(),
                    true, prev.createdAt(), prev.items(), prev.paymentHistory(),
                    prev.userId(), prev.trackingNote(), prev.updatedAt(), prev.statusHistory()
            );
        }

        String paymentMethod = normalizePaymentMethod(req.paymentMethod());
        String cartToken = req.cartToken() != null ? req.cartToken().trim() : "";

        List<OrderItemResponse> resolvedItems = resolveOrderItems(cartToken, req.items());
        if (resolvedItems.isEmpty()) {
            throw new IllegalArgumentException("Your cart is empty. Please add at least one product before checking out.");
        }

        for (OrderItemResponse item : resolvedItems) {
            ProductResponse prod = productRepository.findAnyById(item.productId())
                    .orElseThrow(() -> new IllegalArgumentException("Product '" + item.productId() + "' does not exist."));
            if (!prod.available()) {
                throw new IllegalStateException("Product '" + prod.name() + "' is currently unavailable.");
            }
            if (prod.stockQuantity() < item.quantity()) {
                throw new IllegalStateException(
                        "Insufficient stock for '" + prod.name() + "'. Available: " + prod.stockQuantity() + "."
                );
            }
        }

        BigDecimal subtotal = resolvedItems.stream()
                .map(OrderItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2);
        BigDecimal deliveryFee = CartRepository.calculateDeliveryFee(subtotal);
        BigDecimal totalAmount = subtotal.add(deliveryFee).setScale(2);

        String orderId = generateOrderId();
        String initialNote = "Academic demonstration order initialized. Awaiting simulated payment confirmation.";
        String trackingNote = "Order placed. Awaiting simulated payment confirmation.";
        String actor = caller != null ? caller.email() : "CUSTOMER";

        jdbc.update(
                """
                INSERT INTO orders (
                    order_id, idempotency_key, user_id, cart_token, customer_name, email, phone,
                    delivery_address, city, state, pincode, subtotal, delivery_fee, total_amount,
                    currency, order_status, payment_method, payment_status, payment_reference,
                    payment_note, tracking_note, updated_by
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'INR', 'PENDING_PAYMENT', ?, 'PENDING', NULL, ?, ?, ?)
                """,
                orderId, idempotencyKey, callerUserId, cartToken.isBlank() ? null : cartToken,
                req.customerName().trim(), req.email().trim(), req.phone().trim(),
                req.deliveryAddress().trim(), req.city().trim(), req.state().trim(), req.pincode().trim(),
                subtotal, deliveryFee, totalAmount, paymentMethod, initialNote, trackingNote, actor
        );

        for (OrderItemResponse item : resolvedItems) {
            jdbc.update(
                    """
                    INSERT INTO order_items (order_id, product_id, product_name, unit_price, quantity, line_total, image_url)
                    VALUES (?, ?, ?, ?, ?, ?, ?)
                    """,
                    orderId, item.productId(), item.productName(), item.unitPrice(),
                    item.quantity(), item.lineTotal(), item.imageUrl()
            );
        }

        recordStatusHistory(orderId, null, "PENDING_PAYMENT", trackingNote, actor);

        if (callerUserId != null) {
            notificationService.createNotification(
                    callerUserId,
                    orderId,
                    "Order Placed (" + orderId + ")",
                    "Your JewelWise order for ₹" + totalAmount.toPlainString() + " has been created and is awaiting simulated payment.",
                    "ORDER_CREATED"
            );
        }

        return getOrder(orderId);
    }

    private List<OrderItemResponse> resolveOrderItems(String cartToken, List<OrderItemRequest> requestItems) {
        if (cartToken != null && !cartToken.isBlank()) {
            CartResponse cart = cartRepository.getCart(cartToken);
            if (!cart.unavailableItems().isEmpty()) {
                String names = cart.unavailableItems().stream()
                        .map(CartItemResponse::productName)
                        .reduce((a, b) -> a + ", " + b)
                        .orElse("unavailable item");
                throw new IllegalStateException("Please remove unavailable items before checkout: " + names);
            }
            if (!cart.items().isEmpty()) {
                return cart.items().stream()
                        .map(ci -> new OrderItemResponse(
                                ci.productId(), ci.productName(), ci.unitPrice(),
                                ci.quantity(), ci.lineTotal(), ci.imageUrl()
                        ))
                        .toList();
            }
        }

        if (requestItems == null || requestItems.isEmpty()) {
            return List.of();
        }

        Map<String, Integer> mergedQuantities = new LinkedHashMap<>();
        for (OrderItemRequest item : requestItems) {
            mergedQuantities.merge(item.productId().trim(), item.quantity(),
                    (a, b) -> Math.min(CartRepository.MAX_ITEM_QUANTITY, a + b));
        }

        List<OrderItemResponse> resolved = new ArrayList<>();
        for (Map.Entry<String, Integer> entry : mergedQuantities.entrySet()) {
            ProductResponse product = productRepository.findAnyById(entry.getKey())
                    .orElseThrow(() -> new IllegalArgumentException("Product '" + entry.getKey() + "' does not exist."));
            if (!product.available()) {
                throw new IllegalStateException("Product '" + product.name() + "' is currently unavailable.");
            }
            int qty = entry.getValue();
            BigDecimal lineTotal = product.price().multiply(BigDecimal.valueOf(qty)).setScale(2);
            resolved.add(new OrderItemResponse(
                    product.id(), product.name(), product.price(), qty, lineTotal, product.imageUrl()
            ));
        }
        return resolved;
    }

    @Transactional
    public OrderResponse processSimulatedPayment(String orderId, SimulatedPaymentRequest req) {
        AuthenticatedUser caller = AuthContext.getCurrentUser();
        OrderResponse current = findByOrderId(orderId)
                .orElseThrow(() -> new NoSuchElementException("Order '" + orderId + "' was not found."));
        enforceOrderReadAccess(current, caller);

        if ("CONFIRMED".equals(current.orderStatus()) && "SUCCESS".equals(current.paymentStatus())) {
            throw new IllegalStateException("Payment has already been completed for order " + orderId + ".");
        }

        String method = req.paymentMethod() != null && !req.paymentMethod().isBlank()
                ? normalizePaymentMethod(req.paymentMethod())
                : current.paymentMethod();
        String outcome = req.outcome().trim().toUpperCase(Locale.ROOT);

        String newOrderStatus;
        String newPaymentStatus;
        String paymentReference = "SIM-" + UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        String defaultMessage;
        String trackingNote;

        switch (outcome) {
            case "SUCCESS" -> {
                newOrderStatus = "CONFIRMED";
                newPaymentStatus = "SUCCESS";
                defaultMessage = "Simulated payment succeeded (academic demo; no real financial transaction occurred).";
                trackingNote = "Payment confirmed via " + method + ". Order is confirmed for preparation.";
            }
            case "FAILED" -> {
                newOrderStatus = "PAYMENT_FAILED";
                newPaymentStatus = "FAILED";
                defaultMessage = "Simulated payment declined. Your cart remains preserved so you can retry.";
                trackingNote = "Simulated payment declined. Awaiting payment retry.";
            }
            case "CANCELLED" -> {
                newOrderStatus = "CANCELLED";
                newPaymentStatus = "CANCELLED";
                defaultMessage = "Simulated payment was cancelled by the user. No charge occurred and cart remains preserved.";
                trackingNote = "Order cancelled by user during simulated payment.";
            }
            default -> throw new IllegalArgumentException("Unsupported payment outcome: " + outcome);
        }

        if ("SUCCESS".equals(outcome) && !STOCK_RESERVED_STATUSES.contains(current.orderStatus())) {
            reserveOrderStock(current.items());
        }

        String statusMessage = (req.note() != null && !req.note().isBlank()) ? req.note().trim() : defaultMessage;
        String paymentId = "PAY-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase(Locale.ROOT);
        String actor = caller != null ? caller.email() : "PAYMENT_SIMULATOR";

        jdbc.update(
                """
                INSERT INTO payments (payment_id, order_id, payment_method, outcome, amount, currency, status_message, is_simulated)
                VALUES (?, ?, ?, ?, ?, 'INR', ?, TRUE)
                """,
                paymentId, orderId, method, outcome, current.totalAmount(), statusMessage
        );

        jdbc.update(
                """
                UPDATE orders
                SET order_status = ?, payment_method = ?, payment_status = ?,
                    payment_reference = ?, payment_note = ?, tracking_note = ?,
                    updated_by = ?, updated_at = CURRENT_TIMESTAMP
                WHERE order_id = ?
                """,
                newOrderStatus, method, newPaymentStatus, paymentReference, statusMessage, trackingNote, actor, orderId
        );

        recordStatusHistory(orderId, current.orderStatus(), newOrderStatus, trackingNote, actor);

        if ("SUCCESS".equals(outcome)) {
            List<String> tokens = jdbc.query(
                    "SELECT cart_token FROM orders WHERE order_id = ?",
                    (rs, rowNum) -> rs.getString("cart_token"),
                    orderId
            );
            if (!tokens.isEmpty() && tokens.get(0) != null && !tokens.get(0).isBlank()) {
                cartRepository.clearCart(tokens.get(0));
            }
        }

        if (current.userId() != null) {
            switch (outcome) {
                case "SUCCESS" -> notificationService.createNotification(
                        current.userId(),
                        orderId,
                        "Order Confirmed (" + orderId + ")",
                        "Simulated payment (" + method + ") succeeded. Your order is now confirmed.",
                        "PAYMENT_SUCCESS"
                );
                case "FAILED" -> notificationService.createNotification(
                        current.userId(),
                        orderId,
                        "Payment Failed (" + orderId + ")",
                        "Simulated payment was declined for " + orderId + ". Your cart items remain preserved.",
                        "PAYMENT_FAILED"
                );
                case "CANCELLED" -> notificationService.createNotification(
                        current.userId(),
                        orderId,
                        "Order Cancelled (" + orderId + ")",
                        "Simulated payment was cancelled for order " + orderId + ".",
                        "ORDER_CANCELLED"
                );
            }
        }

        return getOrder(orderId);
    }

    public OrderResponse getOrder(String orderId) {
        OrderResponse order = findByOrderId(orderId)
                .orElseThrow(() -> new NoSuchElementException("Order '" + orderId + "' was not found."));
        enforceOrderReadAccess(order, AuthContext.getCurrentUser());
        return order;
    }

    public List<OrderResponse> getOrdersForUser(long userId) {
        return findMany("WHERE user_id = ? ORDER BY created_at DESC", userId);
    }

    public OrderResponse getUserOrder(long userId, String orderId) {
        OrderResponse order = findByOrderId(orderId)
                .orElseThrow(() -> new NoSuchElementException("Order '" + orderId + "' was not found."));
        if (order.userId() == null || !order.userId().equals(userId)) {
            throw new ForbiddenException("You do not have permission to view this order.");
        }
        return order;
    }

    public List<OrderResponse> listAllOrdersForAdmin(String status, String q) {
        StringBuilder where = new StringBuilder("WHERE 1=1 ");
        List<Object> args = new ArrayList<>();
        if (status != null && !status.isBlank() && !status.equalsIgnoreCase("ALL")) {
            where.append(" AND UPPER(order_status) = UPPER(?) ");
            args.add(status.trim());
        }
        if (q != null && !q.isBlank()) {
            where.append(" AND (LOWER(order_id) LIKE ? OR LOWER(customer_name) LIKE ? OR LOWER(email) LIKE ? OR LOWER(phone) LIKE ?) ");
            String term = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
            args.add(term);
            args.add(term);
            args.add(term);
            args.add(term);
        }
        where.append(" ORDER BY created_at DESC ");
        return findMany(where.toString(), args.toArray());
    }

    public OrderResponse getOrderForAdmin(String orderId) {
        return findByOrderId(orderId)
                .orElseThrow(() -> new NoSuchElementException("Order '" + orderId + "' was not found."));
    }

    @Transactional
    public OrderResponse updateOrderStatusByAdmin(String rawOrderId, AdminOrderStatusRequest req, String adminEmail) {
        String orderId = rawOrderId == null ? "" : rawOrderId.trim();
        OrderResponse current = findByOrderId(orderId)
                .orElseThrow(() -> new NoSuchElementException("Order '" + orderId + "' was not found."));

        String newStatus = req.status().trim().toUpperCase(Locale.ROOT);
        if (!ALLOWED_ORDER_STATUSES.contains(newStatus)) {
            throw new IllegalArgumentException(
                    "Unsupported order status '" + newStatus + "'. Allowed: " + String.join(", ", ALLOWED_ORDER_STATUSES)
            );
        }

        boolean wasStockReserved = STOCK_RESERVED_STATUSES.contains(current.orderStatus());
        boolean willReserveStock = STOCK_RESERVED_STATUSES.contains(newStatus);
        if (!wasStockReserved && willReserveStock) {
            reserveOrderStock(current.items());
        } else if (wasStockReserved && "CANCELLED".equals(newStatus)) {
            restoreOrderStock(current.items());
        }

        String resolvedNote = req.resolvedNote();
        String trackingNote = resolvedNote != null
                ? resolvedNote
                : defaultTrackingNoteForStatus(newStatus);
        String actor = (adminEmail != null && !adminEmail.isBlank()) ? adminEmail : "ADMIN";

        jdbc.update(
                """
                UPDATE orders
                SET order_status = ?, tracking_note = ?, updated_by = ?, updated_at = CURRENT_TIMESTAMP
                WHERE order_id = ?
                """,
                newStatus, trackingNote, actor, orderId
        );

        recordStatusHistory(orderId, current.orderStatus(), newStatus, trackingNote, actor);

        if (current.userId() != null) {
            String prettyStatus = formatStatusLabel(newStatus);
            notificationService.createNotification(
                    current.userId(),
                    orderId,
                    "Order " + prettyStatus + " (" + orderId + ")",
                    trackingNote,
                    "ORDER_STATUS_UPDATE"
            );
        }

        return findByOrderId(orderId).orElseThrow();
    }

    private void reserveOrderStock(List<OrderItemResponse> items) {
        for (OrderItemResponse item : items) {
            int updated = jdbc.update(
                    """
                    UPDATE products
                    SET stock_quantity = stock_quantity - ?, updated_at = CURRENT_TIMESTAMP
                    WHERE product_id = ? AND stock_quantity >= ?
                    """,
                    item.quantity(), item.productId(), item.quantity()
            );
            if (updated == 0) {
                throw new IllegalStateException(
                        "Insufficient stock to confirm item '" + item.productName() + "' (" + item.productId() + ")."
                );
            }
        }
    }

    private void restoreOrderStock(List<OrderItemResponse> items) {
        for (OrderItemResponse item : items) {
            jdbc.update(
                    """
                    UPDATE products
                    SET stock_quantity = stock_quantity + ?, updated_at = CURRENT_TIMESTAMP
                    WHERE product_id = ?
                    """,
                    item.quantity(), item.productId()
            );
        }
    }

    private void recordStatusHistory(String orderId, String prevStatus, String newStatus, String note, String changedBy) {
        jdbc.update(
                """
                INSERT INTO order_status_history (order_id, previous_status, new_status, note, changed_by)
                VALUES (?, ?, ?, ?, ?)
                """,
                orderId, prevStatus, newStatus, note, changedBy
        );
    }

    private void enforceOrderReadAccess(OrderResponse order, AuthenticatedUser caller) {
        if (order.userId() == null) {
            return;
        }
        if (caller == null) {
            throw new UnauthorizedException("Please sign in to access this account order.");
        }
        if (!order.userId().equals(caller.userId()) && !caller.isAdmin()) {
            throw new ForbiddenException("You do not have permission to view this order.");
        }
    }

    private Optional<OrderResponse> findByOrderId(String orderId) {
        List<OrderResponse> rows = findMany("WHERE order_id = ?", orderId);
        return rows.stream().findFirst();
    }

    private Optional<OrderResponse> findByIdempotencyKey(String key) {
        List<OrderResponse> rows = findMany("WHERE idempotency_key = ?", key);
        return rows.stream().findFirst();
    }

    private List<OrderResponse> findMany(String whereClause, Object... params) {
        return jdbc.query(
                "SELECT order_id, idempotency_key, user_id, customer_name, email, phone, delivery_address, city, state, pincode, " +
                "subtotal, delivery_fee, total_amount, currency, order_status, payment_method, payment_status, " +
                "payment_reference, payment_note, tracking_note, created_at, updated_at FROM orders " + whereClause,
                (rs, rowNum) -> {
                    String oid = rs.getString("order_id");
                    Timestamp createdTs = rs.getTimestamp("created_at");
                    Timestamp updatedTs = rs.getTimestamp("updated_at");
                    Number userIdNum = (Number) rs.getObject("user_id");
                    Long uid = userIdNum != null ? userIdNum.longValue() : null;
                    List<OrderItemResponse> items = findOrderItems(oid);
                    List<PaymentRecordResponse> payments = findPaymentHistory(oid);
                    List<OrderStatusHistoryResponse> statusHistory = findStatusHistory(oid);
                    return new OrderResponse(
                            oid,
                            rs.getString("idempotency_key"),
                            rs.getString("customer_name"),
                            rs.getString("email"),
                            rs.getString("phone"),
                            rs.getString("delivery_address"),
                            rs.getString("city"),
                            rs.getString("state"),
                            rs.getString("pincode"),
                            rs.getBigDecimal("subtotal"),
                            rs.getBigDecimal("delivery_fee"),
                            rs.getBigDecimal("total_amount"),
                            rs.getString("currency"),
                            rs.getString("order_status"),
                            rs.getString("payment_method"),
                            rs.getString("payment_status"),
                            rs.getString("payment_reference"),
                            rs.getString("payment_note"),
                            true,
                            false,
                            createdTs != null ? createdTs.toInstant().toString() : "",
                            items,
                            payments,
                            uid,
                            rs.getString("tracking_note"),
                            updatedTs != null ? updatedTs.toInstant().toString() : "",
                            statusHistory
                    );
                },
                params
        );
    }

    private List<OrderItemResponse> findOrderItems(String orderId) {
        return jdbc.query(
                "SELECT product_id, product_name, unit_price, quantity, line_total, image_url FROM order_items WHERE order_id = ? ORDER BY order_item_id ASC",
                (rs, rowNum) -> new OrderItemResponse(
                        rs.getString("product_id"),
                        rs.getString("product_name"),
                        rs.getBigDecimal("unit_price"),
                        rs.getInt("quantity"),
                        rs.getBigDecimal("line_total"),
                        rs.getString("image_url")
                ),
                orderId
        );
    }

    private List<PaymentRecordResponse> findPaymentHistory(String orderId) {
        return jdbc.query(
                "SELECT payment_id, payment_method, outcome, amount, currency, status_message, is_simulated, created_at FROM payments WHERE order_id = ? ORDER BY created_at DESC",
                (rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("created_at");
                    return new PaymentRecordResponse(
                            rs.getString("payment_id"),
                            rs.getString("payment_method"),
                            rs.getString("outcome"),
                            rs.getBigDecimal("amount"),
                            rs.getString("currency"),
                            rs.getString("status_message"),
                            rs.getBoolean("is_simulated"),
                            ts != null ? ts.toInstant().toString() : ""
                    );
                },
                orderId
        );
    }

    private List<OrderStatusHistoryResponse> findStatusHistory(String orderId) {
        return jdbc.query(
                """
                SELECT previous_status, new_status, note, changed_by, created_at
                FROM order_status_history
                WHERE order_id = ?
                ORDER BY history_id ASC
                """,
                (rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("created_at");
                    return new OrderStatusHistoryResponse(
                            rs.getString("previous_status"),
                            rs.getString("new_status"),
                            rs.getString("note"),
                            rs.getString("changed_by"),
                            ts != null ? ts.toInstant().toString() : ""
                    );
                },
                orderId
        );
    }

    private String defaultTrackingNoteForStatus(String status) {
        return switch (status) {
            case "CONFIRMED" -> "Your order is confirmed and queued for packaging.";
            case "PROCESSING" -> "Your jewellery order is being inspected and prepared.";
            case "PACKED" -> "Your order has been securely packed for dispatch.";
            case "SHIPPED" -> "Your parcel has shipped via insured courier.";
            case "OUT_FOR_DELIVERY" -> "Your parcel is out for delivery today.";
            case "DELIVERED" -> "Your JewelWise order has been delivered.";
            case "CANCELLED" -> "Order cancelled by administrator; reserved stock restored.";
            default -> "Order status updated to " + formatStatusLabel(status) + ".";
        };
    }

    private String formatStatusLabel(String status) {
        if (status == null || status.isBlank()) return "";
        String[] parts = status.toLowerCase(Locale.ROOT).split("_");
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < parts.length; i++) {
            if (parts[i].isEmpty()) continue;
            if (i > 0) sb.append(' ');
            sb.append(Character.toUpperCase(parts[i].charAt(0))).append(parts[i].substring(1));
        }
        return sb.toString();
    }

    private String generateOrderId() {
        String datePart = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        return "JW-" + datePart + "-" + randomPart;
    }
}
