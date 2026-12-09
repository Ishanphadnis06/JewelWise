package com.jewelwise;

import com.jewelwise.cart.CartController;
import com.jewelwise.cart.CartItemRequest;
import com.jewelwise.cart.CartResponse;
import com.jewelwise.cart.UpdateCartQuantityRequest;
import com.jewelwise.chat.ChatController;
import com.jewelwise.chat.ChatRequest;
import com.jewelwise.chat.ChatResponse;
import com.jewelwise.order.CreateOrderRequest;
import com.jewelwise.order.OrderController;
import com.jewelwise.order.OrderResponse;
import com.jewelwise.order.SimulatedPaymentRequest;
import com.jewelwise.product.ProductController;
import com.jewelwise.product.ProductResponse;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest
class JewelwiseBackendApplicationTests {

    @Autowired
    private HelloController helloController;

    @Autowired
    private ProductController productController;

    @Autowired
    private CartController cartController;

    @Autowired
    private OrderController orderController;

    @Autowired
    private ChatController chatController;

    @Autowired
    private JdbcTemplate jdbc;

    @Test
    void healthEndpointReports70Products() {
        ResponseEntity<Map<String, Object>> resp = helloController.checkHealth();
        assertEquals(HttpStatus.OK, resp.getStatusCode());
        assertNotNull(resp.getBody());
        assertEquals("UP", resp.getBody().get("status"));
        assertEquals(70, resp.getBody().get("availableProducts"));
    }

    @Test
    void catalogueHas70ProductsAnd10PerCategoryWithCompleteSpecs() {
        List<ProductResponse> all = productController.getProducts(null, null, null, null, null, null, null, null, null, null);
        assertEquals(70, all.size());

        for (ProductResponse p : all) {
            assertNotNull(p.purityKaratage(), "Missing purityKaratage on " + p.id());
            assertFalse(p.purityKaratage().isBlank(), "Blank purityKaratage on " + p.id());
            assertNotNull(p.designDetails(), "Missing designDetails on " + p.id());
            assertFalse(p.designDetails().isBlank(), "Blank designDetails on " + p.id());
            assertNotNull(p.dimensions(), "Missing dimensions on " + p.id());
            assertFalse(p.dimensions().isBlank(), "Blank dimensions on " + p.id());
            assertNotNull(p.weight(), "Missing weight on " + p.id());
            assertFalse(p.weight().isBlank(), "Blank weight on " + p.id());
            assertNotNull(p.styleCharacteristics(), "Missing styleCharacteristics on " + p.id());
            assertNotNull(p.careInstructions(), "Missing careInstructions on " + p.id());
            assertNotNull(p.collectionTag(), "Missing collectionTag on " + p.id());
            assertTrue(p.illustrativeSpecification(), "illustrativeSpecification should be true on " + p.id());

            // Non-gold items must never claim solid gold karatage
            if (!p.isGold()) {
                assertFalse(
                        p.purityKaratage().matches(".*\\b(14K|18K|22K|24K)\\s+Solid\\s+Gold.*"),
                        "Non-gold product incorrectly claims gold karatage: " + p.id()
                );
            }
        }

        Map<String, Object> meta = productController.getCatalogueMetadata();
        assertEquals(70L, ((Number) meta.get("totalProducts")).longValue());
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> categories = (List<Map<String, Object>>) meta.get("categories");
        assertEquals(7, categories.size());
        for (Map<String, Object> cat : categories) {
            assertEquals(10, ((Number) cat.get("count")).intValue(), "Category count mismatch for " + cat.get("category"));
        }
    }

    @Test
    void searchCollectionAndFiltersWorkAcrossAttributes() {
        List<ProductResponse> diamondMatches = productController.getProducts("diamond", null, null, null, null, null, null, null, null, null);
        assertFalse(diamondMatches.isEmpty());
        assertTrue(diamondMatches.stream().anyMatch(p -> p.id().equals("RIN-001")));

        List<ProductResponse> workRings = productController.getProducts(null, "Rings", null, null, "Professional/Work", null, null, null, null, null);
        assertFalse(workRings.isEmpty());
        assertTrue(workRings.stream().anyMatch(p -> p.id().equals("RIN-004")));

        List<ProductResponse> under1000 = productController.getProducts(null, null, null, null, null, null, null, new BigDecimal("1000"), "price_asc", null);
        assertFalse(under1000.isEmpty());
        assertTrue(under1000.stream().allMatch(p -> p.price().compareTo(new BigDecimal("1000")) <= 0));

        List<ProductResponse> bestSellers = productController.getProducts(null, null, null, null, null, null, null, null, null, "BEST_SELLER");
        assertFalse(bestSellers.isEmpty());
        assertTrue(bestSellers.stream().allMatch(p -> "BEST_SELLER".equals(p.collectionTag())));
    }

    @Test
    void cartPersistsCalculatesAndHandlesUnavailableProducts() {
        String token = "test-cart-" + UUID.randomUUID();
        CartResponse empty = cartController.getCart(token);
        assertEquals(0, empty.totalItemCount());
        assertEquals(new BigDecimal("0.00"), empty.totalAmount());

        // Add BRA-001 (699 INR -> +99 delivery = 798)
        CartResponse afterAdd = cartController.addItem(new CartItemRequest(token, "BRA-001", 1));
        assertEquals(1, afterAdd.totalItemCount());
        assertEquals(new BigDecimal("699.00"), afterAdd.subtotal());
        assertEquals(new BigDecimal("99.00"), afterAdd.deliveryFee());
        assertEquals(new BigDecimal("798.00"), afterAdd.totalAmount());

        // Update quantity to 3 (2097 INR -> free delivery >= 2000)
        CartResponse afterUpdate = cartController.updateQuantity("BRA-001", new UpdateCartQuantityRequest(token, 3));
        assertEquals(3, afterUpdate.totalItemCount());
        assertEquals(new BigDecimal("2097.00"), afterUpdate.subtotal());
        assertEquals(new BigDecimal("0.00"), afterUpdate.deliveryFee());
        assertEquals(new BigDecimal("2097.00"), afterUpdate.totalAmount());

        // Simulate product becoming unavailable
        jdbc.update("UPDATE products SET is_available = FALSE WHERE product_id = 'BRA-001'");
        try {
            CartResponse withUnavailable = cartController.getCart(token);
            assertEquals(0, withUnavailable.items().size());
            assertEquals(1, withUnavailable.unavailableItems().size());
        } finally {
            jdbc.update("UPDATE products SET is_available = TRUE WHERE product_id = 'BRA-001'");
        }

        CartResponse afterRemove = cartController.removeItem("BRA-001", token);
        assertEquals(0, afterRemove.totalItemCount());
    }

    @Test
    void checkoutIdempotencyAndSimulatedPaymentOutcomes() {
        String token = "test-order-cart-" + UUID.randomUUID();
        cartController.addItem(new CartItemRequest(token, "PEN-001", 1)); // 599
        cartController.addItem(new CartItemRequest(token, "RIN-005", 1)); // 1699 -> subtotal 2298, free delivery

        String idemKey = "idem-" + UUID.randomUUID();
        CreateOrderRequest orderReq = new CreateOrderRequest(
                idemKey,
                token,
                "Aarav Sharma",
                "aarav@example.com",
                "9876543210",
                "42 MG Road, Indiranagar",
                "Bengaluru",
                "Karnataka",
                "560038",
                "SIMULATED_UPI",
                null
        );

        ResponseEntity<OrderResponse> createdResp = orderController.createOrder(orderReq);
        assertEquals(HttpStatus.CREATED, createdResp.getStatusCode());
        OrderResponse order = createdResp.getBody();
        assertNotNull(order);
        assertTrue(order.orderId().startsWith("JW-"));
        assertEquals("PENDING_PAYMENT", order.orderStatus());
        assertEquals(new BigDecimal("2298.00"), order.totalAmount());
        assertEquals(2, order.items().size());

        // Cart must STILL contain items while payment is pending
        assertEquals(2, cartController.getCart(token).totalItemCount());

        // Idempotent replay returns OK with identical orderId
        ResponseEntity<OrderResponse> replayResp = orderController.createOrder(orderReq);
        assertEquals(HttpStatus.OK, replayResp.getStatusCode());
        assertNotNull(replayResp.getBody());
        assertTrue(replayResp.getBody().idempotentReplay());
        assertEquals(order.orderId(), replayResp.getBody().orderId());

        // Simulated FAILED payment preserves cart
        OrderResponse failed = orderController.processSimulatedPayment(
                order.orderId(),
                new SimulatedPaymentRequest("FAILED", "SIMULATED_UPI", "Simulated bank decline")
        ).getBody();
        assertNotNull(failed);
        assertEquals("PAYMENT_FAILED", failed.orderStatus());
        assertEquals("FAILED", failed.paymentStatus());
        assertEquals(2, cartController.getCart(token).totalItemCount());

        // Simulated CANCELLED payment preserves cart
        OrderResponse cancelled = orderController.processSimulatedPayment(
                order.orderId(),
                new SimulatedPaymentRequest("CANCELLED", "SIMULATED_CARD", "User cancelled")
        ).getBody();
        assertNotNull(cancelled);
        assertEquals("CANCELLED", cancelled.orderStatus());
        assertEquals("CANCELLED", cancelled.paymentStatus());
        assertEquals(2, cartController.getCart(token).totalItemCount());

        // Simulated SUCCESS payment confirms order and clears cart
        OrderResponse paid = orderController.processSimulatedPayment(
                order.orderId(),
                new SimulatedPaymentRequest("SUCCESS", "SIMULATED_UPI", null)
        ).getBody();
        assertNotNull(paid);
        assertEquals("CONFIRMED", paid.orderStatus());
        assertEquals("SUCCESS", paid.paymentStatus());
        assertEquals(3, paid.paymentHistory().size());
        assertEquals(0, cartController.getCart(token).totalItemCount());

        // Duplicate payment on already CONFIRMED order throws IllegalStateException (409)
        assertThrows(IllegalStateException.class, () -> orderController.processSimulatedPayment(
                order.orderId(),
                new SimulatedPaymentRequest("SUCCESS", "SIMULATED_UPI", null)
        ));
    }

    @Test
    void chatbotUsesRealCatalogueRecords() {
        ChatResponse ringReply = chatController.chat(new ChatRequest("Show gold rings under 15000"));
        assertNotNull(ringReply);
        assertFalse(ringReply.suggestions().isEmpty());
        assertTrue(ringReply.suggestions().stream().allMatch(p -> p.category().equals("Rings")));
        assertTrue(ringReply.suggestions().stream().allMatch(p -> p.price().compareTo(new BigDecimal("15000")) <= 0));

        ChatResponse tradeoffReply = chatController.chat(new ChatRequest("How do trade-offs work?"));
        assertTrue(tradeoffReply.reply().contains("Budget (30%)"));
    }
}
