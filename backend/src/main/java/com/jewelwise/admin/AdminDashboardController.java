package com.jewelwise.admin;

import com.jewelwise.auth.AuthContext;
import com.jewelwise.auth.AuthenticatedUser;
import com.jewelwise.order.AdminOrderStatusRequest;
import com.jewelwise.order.OrderResponse;
import com.jewelwise.order.OrderService;
import com.jewelwise.product.ProductRepository;
import com.jewelwise.product.ProductResponse;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.sql.Timestamp;
import java.util.*;

@RestController
@RequestMapping("/api/admin")
public class AdminDashboardController {

    private final JdbcTemplate jdbc;
    private final OrderService orderService;
    private final ProductRepository productRepository;

    public AdminDashboardController(JdbcTemplate jdbc, OrderService orderService, ProductRepository productRepository) {
        this.jdbc = jdbc;
        this.orderService = orderService;
        this.productRepository = productRepository;
    }

    public record AdminCustomerSummary(
            long userId,
            String fullName,
            String email,
            String phone,
            String role,
            boolean active,
            String city,
            String state,
            String preferredMaterial,
            String preferredCategory,
            BigDecimal preferredBudget,
            int orderCount,
            BigDecimal totalSpent,
            String createdAt
    ) {}

    @GetMapping("/orders")
    public ResponseEntity<List<OrderResponse>> listOrders(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String q) {
        AuthContext.requireAdmin();
        return ResponseEntity.ok(orderService.listAllOrdersForAdmin(status, q));
    }

    @GetMapping("/orders/{orderId}")
    public ResponseEntity<OrderResponse> getOrder(@PathVariable String orderId) {
        AuthContext.requireAdmin();
        return ResponseEntity.ok(orderService.getOrderForAdmin(orderId.trim()));
    }

    @PatchMapping("/orders/{orderId}/status")
    public ResponseEntity<OrderResponse> updateOrderStatus(
            @PathVariable String orderId,
            @Valid @RequestBody AdminOrderStatusRequest request) {
        AuthenticatedUser admin = AuthContext.requireAdmin();
        return ResponseEntity.ok(orderService.updateOrderStatusByAdmin(orderId, request, admin.email()));
    }

    @GetMapping("/customers")
    public ResponseEntity<List<AdminCustomerSummary>> listCustomers(@RequestParam(required = false) String q) {
        AuthContext.requireAdmin();
        StringBuilder sql = new StringBuilder(
                """
                SELECT u.user_id, u.full_name, u.email, u.phone, u.role, u.is_active,
                       u.city, u.state, u.preferred_material, u.preferred_category,
                       u.preferred_budget, u.created_at,
                       COUNT(o.order_id) AS order_count,
                       COALESCE(SUM(CASE WHEN o.payment_status = 'SUCCESS' AND o.order_status <> 'CANCELLED' THEN o.total_amount ELSE 0 END), 0) AS total_spent
                FROM users u
                LEFT JOIN orders o ON o.user_id = u.user_id
                WHERE 1=1
                """
        );
        List<Object> args = new ArrayList<>();
        if (q != null && !q.isBlank()) {
            sql.append(" AND (LOWER(u.full_name) LIKE ? OR LOWER(u.email) LIKE ? OR LOWER(COALESCE(u.phone,'')) LIKE ?) ");
            String term = "%" + q.trim().toLowerCase(Locale.ROOT) + "%";
            args.add(term);
            args.add(term);
            args.add(term);
        }
        sql.append(
                """
                 GROUP BY u.user_id, u.full_name, u.email, u.phone, u.role, u.is_active,
                          u.city, u.state, u.preferred_material, u.preferred_category,
                          u.preferred_budget, u.created_at
                 ORDER BY u.created_at DESC, u.user_id DESC
                """
        );

        List<AdminCustomerSummary> customers = jdbc.query(
                sql.toString(),
                (rs, rowNum) -> {
                    Timestamp ts = rs.getTimestamp("created_at");
                    BigDecimal spent = rs.getBigDecimal("total_spent");
                    return new AdminCustomerSummary(
                            rs.getLong("user_id"),
                            rs.getString("full_name"),
                            rs.getString("email"),
                            rs.getString("phone"),
                            rs.getString("role"),
                            rs.getBoolean("is_active"),
                            rs.getString("city"),
                            rs.getString("state"),
                            rs.getString("preferred_material"),
                            rs.getString("preferred_category"),
                            rs.getBigDecimal("preferred_budget"),
                            rs.getInt("order_count"),
                            spent != null ? spent : BigDecimal.ZERO,
                            ts != null ? ts.toInstant().toString() : ""
                    );
                },
                args.toArray()
        );
        return ResponseEntity.ok(customers);
    }

    @PatchMapping("/customers/{userId}/status")
    public ResponseEntity<Map<String, Object>> toggleCustomerActive(
            @PathVariable long userId,
            @RequestBody Map<String, Object> body) {
        AuthenticatedUser admin = AuthContext.requireAdmin();
        if (userId == admin.userId()) {
            throw new IllegalStateException("Administrators cannot deactivate their own active account.");
        }
        Object raw = body != null ? body.get("active") : null;
        if (raw == null) {
            throw new IllegalArgumentException("Field 'active' (boolean) is required.");
        }
        boolean active = raw instanceof Boolean b ? b : Boolean.parseBoolean(String.valueOf(raw));

        List<String> roles = jdbc.query(
                "SELECT role FROM users WHERE user_id = ?",
                (rs, rn) -> rs.getString("role"),
                userId
        );
        if (roles.isEmpty()) {
            throw new NoSuchElementException("User ID " + userId + " was not found.");
        }
        if ("ADMIN".equalsIgnoreCase(roles.get(0))) {
            throw new IllegalStateException("Administrator accounts cannot be deactivated from the customer panel.");
        }

        jdbc.update(
                "UPDATE users SET is_active = ?, updated_at = CURRENT_TIMESTAMP WHERE user_id = ?",
                active, userId
        );
        if (!active) {
            jdbc.update("UPDATE user_sessions SET revoked = TRUE WHERE user_id = ?", userId);
        }
        return ResponseEntity.ok(Map.of(
                "userId", userId,
                "active", active,
                "message", active ? "Customer account activated." : "Customer account deactivated."
        ));
    }

    @GetMapping("/stats")
    public ResponseEntity<Map<String, Object>> getDashboardStats() {
        AuthContext.requireAdmin();

        List<ProductResponse> allProducts = productRepository.searchAllForAdmin(null, null, null);
        long activeProducts = allProducts.stream().filter(ProductResponse::available).count();
        long outOfStockProducts = allProducts.stream().filter(p -> p.stockQuantity() <= 0).count();
        List<ProductResponse> lowStockItems = allProducts.stream()
                .filter(p -> p.stockQuantity() <= 5)
                .sorted(Comparator.comparingInt(ProductResponse::stockQuantity).thenComparing(ProductResponse::id))
                .limit(10)
                .toList();

        Integer customerCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE UPPER(role) = 'CUSTOMER'", Integer.class);
        Integer activeCustomers = jdbc.queryForObject(
                "SELECT COUNT(*) FROM users WHERE UPPER(role) = 'CUSTOMER' AND is_active = TRUE", Integer.class);
        Integer totalOrders = jdbc.queryForObject(
                "SELECT COUNT(*) FROM orders", Integer.class);
        BigDecimal confirmedRevenue = jdbc.queryForObject(
                "SELECT COALESCE(SUM(total_amount), 0) FROM orders WHERE payment_status = 'SUCCESS' AND order_status <> 'CANCELLED'",
                BigDecimal.class);
        Integer paidOrdersCount = jdbc.queryForObject(
                "SELECT COUNT(*) FROM orders WHERE payment_status = 'SUCCESS' AND order_status <> 'CANCELLED'",
                Integer.class);

        Map<String, Integer> ordersByStatus = new LinkedHashMap<>();
        for (String status : OrderService.ALLOWED_ORDER_STATUSES) {
            ordersByStatus.put(status, 0);
        }
        jdbc.query(
                "SELECT order_status, COUNT(*) AS cnt FROM orders GROUP BY order_status",
                rs -> {
                    ordersByStatus.put(rs.getString("order_status"), rs.getInt("cnt"));
                }
        );

        List<OrderResponse> recentOrders = orderService.listAllOrdersForAdmin(null, null)
                .stream()
                .limit(6)
                .toList();

        Map<String, Object> stats = new LinkedHashMap<>();
        stats.put("totalProducts", allProducts.size());
        stats.put("activeProducts", activeProducts);
        stats.put("inactiveProducts", allProducts.size() - activeProducts);
        stats.put("outOfStockProducts", outOfStockProducts);
        stats.put("lowStockCount", lowStockItems.size());
        stats.put("lowStockItems", lowStockItems);
        stats.put("totalCustomers", customerCount != null ? customerCount : 0);
        stats.put("activeCustomers", activeCustomers != null ? activeCustomers : 0);
        stats.put("totalOrders", totalOrders != null ? totalOrders : 0);
        stats.put("paidOrdersCount", paidOrdersCount != null ? paidOrdersCount : 0);
        stats.put("confirmedRevenue", confirmedRevenue != null ? confirmedRevenue.setScale(2) : BigDecimal.ZERO.setScale(2));
        stats.put("ordersByStatus", ordersByStatus);
        stats.put("recentOrders", recentOrders);
        return ResponseEntity.ok(stats);
    }
}
