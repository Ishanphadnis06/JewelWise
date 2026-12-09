package com.jewelwise.order;

import com.jewelwise.cart.CartItemResponse;
import com.jewelwise.cart.CartRepository;
import com.jewelwise.cart.CartResponse;
import com.jewelwise.product.ProductRepository;
import com.jewelwise.product.ProductResponse;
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

    private final JdbcTemplate jdbc;
    private final CartRepository cartRepository;
    private final ProductRepository productRepository;

    public OrderService(JdbcTemplate jdbc, CartRepository cartRepository, ProductRepository productRepository) {
        this.jdbc = jdbc;
        this.cartRepository = cartRepository;
        this.productRepository = productRepository;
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
        String idempotencyKey = req.idempotencyKey().trim();
        Optional<OrderResponse> existing = findByIdempotencyKey(idempotencyKey);
        if (existing.isPresent()) {
            OrderResponse prev = existing.get();
            return new OrderResponse(
                    prev.orderId(), prev.idempotencyKey(), prev.customerName(), prev.email(),
                    prev.phone(), prev.deliveryAddress(), prev.city(), prev.state(), prev.pincode(),
                    prev.subtotal(), prev.deliveryFee(), prev.totalAmount(), prev.currency(),
                    prev.orderStatus(), prev.paymentMethod(), prev.paymentStatus(),
                    prev.paymentReference(), prev.paymentNote(), prev.simulatedDemo(),
                    true, prev.createdAt(), prev.items(), prev.paymentHistory()
            );
        }

        String paymentMethod = normalizePaymentMethod(req.paymentMethod());
        String cartToken = req.cartToken() != null ? req.cartToken().trim() : "";

        List<OrderItemResponse> resolvedItems = resolveOrderItems(cartToken, req.items());
        if (resolvedItems.isEmpty()) {
            throw new IllegalArgumentException("Your cart is empty. Please add at least one product before checking out.");
        }

        BigDecimal subtotal = resolvedItems.stream()
                .map(OrderItemResponse::lineTotal)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2);
        BigDecimal deliveryFee = CartRepository.calculateDeliveryFee(subtotal);
        BigDecimal totalAmount = subtotal.add(deliveryFee).setScale(2);

        String orderId = generateOrderId();
        String initialNote = "Academic demonstration order initialized. Awaiting simulated payment confirmation.";

        jdbc.update(
                """
                INSERT INTO orders (
                    order_id, idempotency_key, cart_token, customer_name, email, phone,
                    delivery_address, city, state, pincode, subtotal, delivery_fee, total_amount,
                    currency, order_status, payment_method, payment_status, payment_reference, payment_note
                ) VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, ?, 'INR', 'PENDING_PAYMENT', ?, 'PENDING', NULL, ?)
                """,
                orderId, idempotencyKey, cartToken.isBlank() ? null : cartToken,
                req.customerName().trim(), req.email().trim(), req.phone().trim(),
                req.deliveryAddress().trim(), req.city().trim(), req.state().trim(), req.pincode().trim(),
                subtotal, deliveryFee, totalAmount, paymentMethod, initialNote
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
        OrderResponse current = getOrder(orderId);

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

        switch (outcome) {
            case "SUCCESS" -> {
                newOrderStatus = "CONFIRMED";
                newPaymentStatus = "SUCCESS";
                defaultMessage = "Simulated payment succeeded (academic demo; no real financial transaction occurred).";
            }
            case "FAILED" -> {
                newOrderStatus = "PAYMENT_FAILED";
                newPaymentStatus = "FAILED";
                defaultMessage = "Simulated payment declined. Your cart remains preserved so you can retry.";
            }
            case "CANCELLED" -> {
                newOrderStatus = "CANCELLED";
                newPaymentStatus = "CANCELLED";
                defaultMessage = "Simulated payment was cancelled by the user. No charge occurred and cart remains preserved.";
            }
            default -> throw new IllegalArgumentException("Unsupported payment outcome: " + outcome);
        }

        String statusMessage = (req.note() != null && !req.note().isBlank()) ? req.note().trim() : defaultMessage;
        String paymentId = "PAY-" + UUID.randomUUID().toString().substring(0, 10).toUpperCase(Locale.ROOT);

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
                    payment_reference = ?, payment_note = ?, updated_at = CURRENT_TIMESTAMP
                WHERE order_id = ?
                """,
                newOrderStatus, method, newPaymentStatus, paymentReference, statusMessage, orderId
        );

        // Only clear the cart once payment succeeds — never lose cart before successful order processing.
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

        return getOrder(orderId);
    }

    public OrderResponse getOrder(String orderId) {
        return findByOrderId(orderId)
                .orElseThrow(() -> new NoSuchElementException("Order '" + orderId + "' was not found."));
    }

    private Optional<OrderResponse> findByOrderId(String orderId) {
        return findOne("WHERE order_id = ?", orderId);
    }

    private Optional<OrderResponse> findByIdempotencyKey(String key) {
        return findOne("WHERE idempotency_key = ?", key);
    }

    private Optional<OrderResponse> findOne(String whereClause, String param) {
        List<OrderResponse> rows = jdbc.query(
                "SELECT order_id, idempotency_key, customer_name, email, phone, delivery_address, city, state, pincode, " +
                "subtotal, delivery_fee, total_amount, currency, order_status, payment_method, payment_status, " +
                "payment_reference, payment_note, created_at FROM orders " + whereClause,
                (rs, rowNum) -> {
                    String oid = rs.getString("order_id");
                    Timestamp ts = rs.getTimestamp("created_at");
                    List<OrderItemResponse> items = findOrderItems(oid);
                    List<PaymentRecordResponse> payments = findPaymentHistory(oid);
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
                            ts != null ? ts.toInstant().toString() : "",
                            items,
                            payments
                    );
                },
                param
        );
        return rows.stream().findFirst();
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

    private String generateOrderId() {
        String datePart = LocalDate.now().format(DateTimeFormatter.BASIC_ISO_DATE);
        String randomPart = UUID.randomUUID().toString().replace("-", "").substring(0, 6).toUpperCase(Locale.ROOT);
        return "JW-" + datePart + "-" + randomPart;
    }
}
