package com.jewelwise.cart;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Repository
public class CartRepository {

    public static final BigDecimal FREE_DELIVERY_THRESHOLD = new BigDecimal("2000.00");
    public static final BigDecimal STANDARD_DELIVERY_FEE = new BigDecimal("99.00");
    public static final int MAX_ITEM_QUANTITY = 20;

    private final JdbcTemplate jdbc;

    public CartRepository(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public static BigDecimal calculateDeliveryFee(BigDecimal subtotal) {
        if (subtotal == null || subtotal.compareTo(BigDecimal.ZERO) <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        return subtotal.compareTo(FREE_DELIVERY_THRESHOLD) >= 0
                ? BigDecimal.ZERO.setScale(2)
                : STANDARD_DELIVERY_FEE;
    }

    private void ensureCartExists(String cartToken) {
        Integer exists = jdbc.queryForObject(
                "SELECT COUNT(*) FROM carts WHERE cart_token = ?",
                Integer.class,
                cartToken
        );
        if (exists == null || exists == 0) {
            jdbc.update("INSERT INTO carts (cart_token) VALUES (?)", cartToken);
        } else {
            jdbc.update("UPDATE carts SET updated_at = CURRENT_TIMESTAMP WHERE cart_token = ?", cartToken);
        }
    }

    public CartResponse getCart(String cartToken) {
        if (cartToken == null || cartToken.isBlank()) {
            return new CartResponse(
                    "",
                    List.of(),
                    List.of(),
                    0,
                    BigDecimal.ZERO.setScale(2),
                    BigDecimal.ZERO.setScale(2),
                    FREE_DELIVERY_THRESHOLD,
                    BigDecimal.ZERO.setScale(2),
                    "INR"
            );
        }

        List<CartItemResponse> rows = jdbc.query(
                """
                SELECT ci.product_id, p.product_name, c.category_name, p.finish,
                       p.price, p.currency, ci.quantity, p.image_url, p.is_available
                FROM cart_items ci
                JOIN products p ON p.product_id = ci.product_id
                JOIN categories c ON c.category_id = p.category_id
                WHERE ci.cart_token = ?
                ORDER BY ci.added_at ASC, ci.cart_item_id ASC
                """,
                (rs, rowNum) -> {
                    BigDecimal unitPrice = rs.getBigDecimal("price");
                    int qty = rs.getInt("quantity");
                    BigDecimal lineTotal = unitPrice.multiply(BigDecimal.valueOf(qty));
                    return new CartItemResponse(
                            rs.getString("product_id"),
                            rs.getString("product_name"),
                            rs.getString("category_name"),
                            rs.getString("finish"),
                            unitPrice,
                            rs.getString("currency"),
                            qty,
                            lineTotal,
                            rs.getString("image_url"),
                            rs.getBoolean("is_available")
                    );
                },
                cartToken
        );

        List<CartItemResponse> availableItems = new ArrayList<>();
        List<CartItemResponse> unavailableItems = new ArrayList<>();
        BigDecimal subtotal = BigDecimal.ZERO;
        int totalCount = 0;

        for (CartItemResponse item : rows) {
            if (item.available()) {
                availableItems.add(item);
                subtotal = subtotal.add(item.lineTotal());
                totalCount += item.quantity();
            } else {
                unavailableItems.add(item);
            }
        }

        subtotal = subtotal.setScale(2);
        BigDecimal deliveryFee = calculateDeliveryFee(subtotal);
        BigDecimal totalAmount = subtotal.add(deliveryFee).setScale(2);

        return new CartResponse(
                cartToken,
                availableItems,
                unavailableItems,
                totalCount,
                subtotal,
                deliveryFee,
                FREE_DELIVERY_THRESHOLD,
                totalAmount,
                "INR"
        );
    }

    @Transactional
    public CartResponse addItem(String cartToken, String productId, int quantity) {
        if (quantity < 1 || quantity > MAX_ITEM_QUANTITY) {
            throw new IllegalArgumentException("Quantity must be between 1 and " + MAX_ITEM_QUANTITY + ".");
        }

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT is_available, COALESCE(stock_quantity, 25) AS stock_quantity FROM products WHERE product_id = ?",
                productId
        );
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Product '" + productId + "' was not found in the catalogue.");
        }
        boolean isAvailable = rows.get(0).get("is_available") instanceof Boolean b
                ? b
                : ((Number) rows.get(0).get("is_available")).intValue() != 0;
        int stockQuantity = ((Number) rows.get(0).get("stock_quantity")).intValue();

        if (!isAvailable) {
            throw new IllegalStateException("Product '" + productId + "' is currently unavailable and cannot be added to the cart.");
        }
        if (stockQuantity <= 0) {
            throw new IllegalStateException("Product '" + productId + "' is currently out of stock.");
        }

        ensureCartExists(cartToken);

        List<Integer> existingQty = jdbc.query(
                "SELECT quantity FROM cart_items WHERE cart_token = ? AND product_id = ?",
                (rs, rowNum) -> rs.getInt("quantity"),
                cartToken, productId
        );

        int desiredQty = existingQty.isEmpty()
                ? quantity
                : Math.min(MAX_ITEM_QUANTITY, existingQty.get(0) + quantity);
        if (desiredQty > stockQuantity) {
            throw new IllegalStateException("Only " + stockQuantity + " unit(s) of '" + productId + "' are currently in stock.");
        }

        if (existingQty.isEmpty()) {
            jdbc.update(
                    "INSERT INTO cart_items (cart_token, product_id, quantity) VALUES (?, ?, ?)",
                    cartToken, productId, desiredQty
            );
        } else {
            jdbc.update(
                    "UPDATE cart_items SET quantity = ? WHERE cart_token = ? AND product_id = ?",
                    desiredQty, cartToken, productId
            );
        }

        return getCart(cartToken);
    }

    @Transactional
    public CartResponse updateItemQuantity(String cartToken, String productId, int quantity) {
        if (quantity < 0 || quantity > MAX_ITEM_QUANTITY) {
            throw new IllegalArgumentException("Quantity must be between 0 and " + MAX_ITEM_QUANTITY + ".");
        }
        if (quantity == 0) {
            return removeItem(cartToken, productId);
        }

        List<Map<String, Object>> rows = jdbc.queryForList(
                "SELECT is_available, COALESCE(stock_quantity, 25) AS stock_quantity FROM products WHERE product_id = ?",
                productId
        );
        if (rows.isEmpty()) {
            throw new IllegalArgumentException("Product '" + productId + "' was not found.");
        }
        boolean isAvailable = rows.get(0).get("is_available") instanceof Boolean b
                ? b
                : ((Number) rows.get(0).get("is_available")).intValue() != 0;
        int stockQuantity = ((Number) rows.get(0).get("stock_quantity")).intValue();

        if (!isAvailable) {
            throw new IllegalStateException("Product '" + productId + "' is currently unavailable.");
        }
        if (quantity > stockQuantity) {
            throw new IllegalStateException("Only " + stockQuantity + " unit(s) of '" + productId + "' are currently in stock.");
        }

        ensureCartExists(cartToken);

        int updated = jdbc.update(
                "UPDATE cart_items SET quantity = ? WHERE cart_token = ? AND product_id = ?",
                quantity, cartToken, productId
        );
        if (updated == 0) {
            jdbc.update(
                    "INSERT INTO cart_items (cart_token, product_id, quantity) VALUES (?, ?, ?)",
                    cartToken, productId, quantity
            );
        }

        return getCart(cartToken);
    }

    @Transactional
    public CartResponse removeItem(String cartToken, String productId) {
        if (cartToken != null && !cartToken.isBlank()) {
            jdbc.update("DELETE FROM cart_items WHERE cart_token = ? AND product_id = ?", cartToken, productId);
            jdbc.update("UPDATE carts SET updated_at = CURRENT_TIMESTAMP WHERE cart_token = ?", cartToken);
        }
        return getCart(cartToken);
    }

    @Transactional
    public void clearCart(String cartToken) {
        if (cartToken != null && !cartToken.isBlank()) {
            jdbc.update("DELETE FROM cart_items WHERE cart_token = ?", cartToken);
            jdbc.update("UPDATE carts SET updated_at = CURRENT_TIMESTAMP WHERE cart_token = ?", cartToken);
        }
    }
}
