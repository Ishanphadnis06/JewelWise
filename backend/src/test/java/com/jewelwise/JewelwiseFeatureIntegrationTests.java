package com.jewelwise;

import jakarta.servlet.http.Cookie;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.annotation.DirtiesContext;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;

import java.util.UUID;

import static org.hamcrest.Matchers.*;
import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(properties = {
        "gemini.api-key=",
        "gemini.model=gemini-4-hydrogen"
})
@AutoConfigureMockMvc
@DirtiesContext(classMode = DirtiesContext.ClassMode.AFTER_CLASS)
class JewelwiseFeatureIntegrationTests {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbc;

    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    private Cookie extractSessionCookie(MvcResult result) {
        Cookie cookie = result.getResponse().getCookie("jw_session");
        if (cookie != null && cookie.getValue() != null && !cookie.getValue().isBlank()) {
            return cookie;
        }
        String setCookie = result.getResponse().getHeader("Set-Cookie");
        assertNotNull(setCookie, "Expected Set-Cookie header for jw_session");
        String prefix = "jw_session=";
        int idx = setCookie.indexOf(prefix);
        assertTrue(idx >= 0, "Expected jw_session cookie in header: " + setCookie);
        int end = setCookie.indexOf(';', idx);
        String val = end > idx ? setCookie.substring(idx + prefix.length(), end) : setCookie.substring(idx + prefix.length());
        return new Cookie("jw_session", val);
    }

    @Test
    void customerRegistrationProfileRbAcOrderTimelineNotificationsStockAndPersonalizationFlow() throws Exception {
        String suffix = UUID.randomUUID().toString().substring(0, 8);
        String customerEmail = "ananya." + suffix + "@example.com";
        String otherEmail = "rohan." + suffix + "@example.com";
        String adminEmail = "admin." + suffix + "@example.com";

        // 1. Unauthenticated requests to protected routes are rejected with 401
        mockMvc.perform(get("/api/account/profile"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/orders/my"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notifications"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/admin/stats"))
                .andExpect(status().isUnauthorized());

        // 2. Register Customer 1 & verify PBKDF2 password hashing in DB
        MvcResult regRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Ananya Rao",
                                  "email": "%s",
                                  "phone": "9876543210",
                                  "password": "StrongPassword#1"
                                }
                                """.formatted(customerEmail)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.authenticated").value(true))
                .andExpect(jsonPath("$.user.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.user.email").value(customerEmail))
                .andReturn();

        Cookie customerCookie = extractSessionCookie(regRes);
        String storedHash = jdbc.queryForObject(
                "SELECT password_hash FROM users WHERE email = ?", String.class, customerEmail);
        assertNotNull(storedHash);
        assertTrue(storedHash.startsWith("pbkdf2_sha256$"), "Password must be hashed with PBKDF2-HMAC-SHA256");
        assertNotEquals("StrongPassword#1", storedHash);

        // 3. Customer is blocked with 403 Forbidden from all Admin endpoints
        mockMvc.perform(get("/api/admin/stats").cookie(customerCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/products").cookie(customerCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/orders").cookie(customerCookie))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/customers").cookie(customerCookie))
                .andExpect(status().isForbidden());

        // 4. Customer updates profile & jewellery preferences
        mockMvc.perform(put("/api/account/profile")
                        .cookie(customerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Ananya Rao",
                                  "phone": "9876543210",
                                  "defaultAddress": "22 Indiranagar 100ft Rd",
                                  "city": "Bengaluru",
                                  "state": "Karnataka",
                                  "pincode": "560038",
                                  "preferredMaterial": "Silver",
                                  "preferredCategory": "Rings",
                                  "preferredOutfit": "Casual (Jeans & Top)",
                                  "preferredType": "Daily Wear",
                                  "preferredBudget": 2000
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.preferredMaterial").value("Silver"))
                .andExpect(jsonPath("$.preferredCategory").value("Rings"))
                .andExpect(jsonPath("$.city").value("Bengaluru"));

        // 5. Register Customer 2 to test strict per-user isolation
        MvcResult otherRes = mockMvc.perform(post("/api/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Rohan Verma",
                                  "email": "%s",
                                  "phone": "9123456789",
                                  "password": "AnotherPassword#2"
                                }
                                """.formatted(otherEmail)))
                .andExpect(status().isCreated())
                .andReturn();
        Cookie otherCookie = extractSessionCookie(otherRes);

        // 6. Customer 1 places a checkout order & completes SIMULATED_UPI SUCCESS -> stock decrements & notifications created
        Integer stockBefore = jdbc.queryForObject(
                "SELECT stock_quantity FROM products WHERE product_id = 'RIN-007'", Integer.class);
        assertNotNull(stockBefore);

        String cartToken = "jw_test_" + suffix;
        mockMvc.perform(post("/api/cart/items")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {"cartToken": "%s", "productId": "RIN-007", "quantity": 2}
                                """.formatted(cartToken)))
                .andExpect(status().isOk());

        MvcResult orderRes = mockMvc.perform(post("/api/orders")
                        .cookie(customerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "idempotencyKey": "jw-int-%s",
                                  "cartToken": "%s",
                                  "customerName": "Ananya Rao",
                                  "email": "%s",
                                  "phone": "9876543210",
                                  "deliveryAddress": "22 Indiranagar 100ft Rd",
                                  "city": "Bengaluru",
                                  "state": "Karnataka",
                                  "pincode": "560038",
                                  "paymentMethod": "SIMULATED_UPI"
                                }
                                """.formatted(suffix, cartToken, customerEmail)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderStatus").value("PENDING_PAYMENT"))
                .andReturn();

        String orderId = jsonMapper.readTree(orderRes.getResponse().getContentAsString()).get("orderId").asString();

        mockMvc.perform(post("/api/orders/" + orderId + "/payment")
                        .cookie(customerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"outcome\":\"SUCCESS\",\"paymentMethod\":\"SIMULATED_UPI\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderStatus").value("CONFIRMED"))
                .andExpect(jsonPath("$.paymentStatus").value("SUCCESS"));

        Integer stockAfter = jdbc.queryForObject(
                "SELECT stock_quantity FROM products WHERE product_id = 'RIN-007'", Integer.class);
        assertEquals(stockBefore - 2, stockAfter, "Confirmed order must decrement stock_quantity atomically");

        // 7. Customer 1 can see their order & notifications; Customer 2 is isolated (403 on Customer 1 order)
        mockMvc.perform(get("/api/orders/my/" + orderId).cookie(customerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderId").value(orderId))
                .andExpect(jsonPath("$.statusHistory.length()").value(greaterThanOrEqualTo(2)));

        mockMvc.perform(get("/api/orders/my/" + orderId).cookie(otherCookie))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/api/notifications").cookie(customerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(greaterThanOrEqualTo(1)))
                .andExpect(jsonPath("$.notifications[0].referenceOrderId").value(orderId));

        mockMvc.perform(get("/api/notifications").cookie(otherCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notifications.length()").value(0));

        // 8. Chatbot personalizes open discovery using Customer 1 profile & purchase history
        mockMvc.perform(post("/api/chat")
                        .cookie(customerCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"message\":\"Suggest something nice for my style\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.reply", containsString("saved profile")))
                .andExpect(jsonPath("$.recommendedItems.length()").value(greaterThanOrEqualTo(1)));

        // 9. Bootstrap first Admin (succeeds once, then locked to 403/409 for subsequent callers)
        mockMvc.perform(get("/api/auth/bootstrap-status"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.bootstrapAllowed").value(true));

        MvcResult bootRes = mockMvc.perform(post("/api/auth/bootstrap-admin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Store Admin",
                                  "email": "%s",
                                  "password": "AdminPassword#9"
                                }
                                """.formatted(adminEmail)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.user.role").value("ADMIN"))
                .andReturn();
        Cookie adminCookie = extractSessionCookie(bootRes);

        mockMvc.perform(post("/api/auth/bootstrap-admin")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "fullName": "Rogue Admin",
                                  "email": "rogue@example.com",
                                  "password": "AdminPassword#9"
                                }
                                """))
                .andExpect(status().is4xxClientError());

        // 10. Admin creates a new product -> immediately visible in public GET /api/products; deactivates/deletes cleanly
        MvcResult createProdRes = mockMvc.perform(post("/api/admin/products")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Celestial Kundan Collar",
                                  "category": "Necklaces",
                                  "audience": "Women",
                                  "finish": "Yellow Gold",
                                  "colour": "Antique Gold",
                                  "purityKaratage": "22K Gold-Plated Brass Alloy (Not Solid Gold)",
                                  "isGold": true,
                                  "price": 3299,
                                  "description": "Festive handcrafted collar necklace set with delicate white kundan accents.",
                                  "stockQuantity": 12,
                                  "available": true,
                                  "materials": ["Gold", "Diamond/Stones"],
                                  "outfits": ["Ethnic Wear"],
                                  "types": ["Traditional/Festive"]
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(startsWith("NEC-")))
                .andExpect(jsonPath("$.stockQuantity").value(12))
                .andReturn();

        JsonNode createdProd = jsonMapper.readTree(createProdRes.getResponse().getContentAsString());
        String newProductId = createdProd.get("id").asString();

        mockMvc.perform(get("/api/products").param("q", newProductId))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(newProductId))
                .andExpect(jsonPath("$[0].name").value("Celestial Kundan Collar"));

        // Safe delete conflict check: RIN-007 was ordered so delete returns 409 CONFLICT
        mockMvc.perform(delete("/api/admin/products/RIN-007").cookie(adminCookie))
                .andExpect(status().isConflict());

        // Never-ordered newProductId deletes cleanly
        mockMvc.perform(delete("/api/admin/products/" + newProductId).cookie(adminCookie))
                .andExpect(status().isOk());

        // 11. Admin updates customer's order status to SHIPPED -> Customer receives notification & timeline updates
        mockMvc.perform(patch("/api/admin/orders/" + orderId + "/status")
                        .cookie(adminCookie)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "status": "SHIPPED",
                                  "note": "Dispatched via Insured BlueDart Express"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderStatus").value("SHIPPED"))
                .andExpect(jsonPath("$.trackingNote").value("Dispatched via Insured BlueDart Express"));

        mockMvc.perform(get("/api/notifications").cookie(customerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notifications[0].title", containsString("Shipped")));

        // Admin stats & customers endpoints succeed with accurate counts
        mockMvc.perform(get("/api/admin/stats").cookie(adminCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalProducts").value(70))
                .andExpect(jsonPath("$.totalCustomers").value(2))
                .andExpect(jsonPath("$.totalOrders").value(greaterThanOrEqualTo(1)));

        // Mark all notifications read & verify logout revokes session
        mockMvc.perform(post("/api/notifications/read-all").cookie(customerCookie))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.unreadCount").value(0));

        mockMvc.perform(post("/api/auth/logout").cookie(customerCookie))
                .andExpect(status().isOk());

        mockMvc.perform(get("/api/account/profile").cookie(customerCookie))
                .andExpect(status().isUnauthorized());
    }
}
