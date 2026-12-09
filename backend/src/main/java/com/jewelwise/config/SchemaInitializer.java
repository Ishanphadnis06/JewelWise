package com.jewelwise.config;

import jakarta.annotation.PostConstruct;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Ensures e-commerce persistence tables and additive Batch 1 product specification columns
 * exist at application startup without modifying or dropping existing product catalogue records.
 */
@Component
public class SchemaInitializer {

    private final JdbcTemplate jdbc;

    public SchemaInitializer(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @PostConstruct
    public void ensureEcommerceTables() {
        ensureProductExtendedColumns();

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS carts (
                  cart_token VARCHAR(64) PRIMARY KEY,
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS cart_items (
                  cart_item_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  cart_token VARCHAR(64) NOT NULL,
                  product_id VARCHAR(20) NOT NULL,
                  quantity INT NOT NULL DEFAULT 1,
                  added_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                  CONSTRAINT uq_cart_product UNIQUE (cart_token, product_id),
                  CONSTRAINT chk_cart_qty CHECK (quantity > 0)
                )
                """);

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS orders (
                  order_id VARCHAR(32) PRIMARY KEY,
                  idempotency_key VARCHAR(64) NOT NULL UNIQUE,
                  cart_token VARCHAR(64),
                  customer_name VARCHAR(120) NOT NULL,
                  email VARCHAR(160) NOT NULL,
                  phone VARCHAR(20) NOT NULL,
                  delivery_address TEXT NOT NULL,
                  city VARCHAR(80) NOT NULL,
                  state VARCHAR(80) NOT NULL,
                  pincode VARCHAR(12) NOT NULL,
                  subtotal DECIMAL(10,2) NOT NULL,
                  delivery_fee DECIMAL(10,2) NOT NULL DEFAULT 0.00,
                  total_amount DECIMAL(10,2) NOT NULL,
                  currency CHAR(3) NOT NULL DEFAULT 'INR',
                  order_status VARCHAR(32) NOT NULL,
                  payment_method VARCHAR(40) NOT NULL,
                  payment_status VARCHAR(32) NOT NULL,
                  payment_reference VARCHAR(64),
                  payment_note VARCHAR(255),
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS order_items (
                  order_item_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  order_id VARCHAR(32) NOT NULL,
                  product_id VARCHAR(20) NOT NULL,
                  product_name VARCHAR(120) NOT NULL,
                  unit_price DECIMAL(10,2) NOT NULL,
                  quantity INT NOT NULL,
                  line_total DECIMAL(10,2) NOT NULL,
                  image_url VARCHAR(500)
                )
                """);

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS payments (
                  payment_id VARCHAR(40) PRIMARY KEY,
                  order_id VARCHAR(32) NOT NULL,
                  payment_method VARCHAR(40) NOT NULL,
                  outcome VARCHAR(24) NOT NULL,
                  amount DECIMAL(10,2) NOT NULL,
                  currency CHAR(3) NOT NULL DEFAULT 'INR',
                  status_message VARCHAR(255),
                  is_simulated BOOLEAN NOT NULL DEFAULT TRUE,
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);
    }

    /**
     * Adds Batch 1 specification columns to `products` safely if they are missing,
     * preserving compatibility across existing MySQL databases and H2 test databases.
     */
    private void ensureProductExtendedColumns() {
        DataSource dataSource = jdbc.getDataSource();
        if (dataSource == null) return;

        Set<String> existingColumns = new HashSet<>();
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = conn.getCatalog();
            for (String tableCandidate : new String[]{"products", "PRODUCTS"}) {
                try (ResultSet rs = meta.getColumns(catalog, null, tableCandidate, null)) {
                    while (rs.next()) {
                        String col = rs.getString("COLUMN_NAME");
                        if (col != null) {
                            existingColumns.add(col.toLowerCase(Locale.ROOT));
                        }
                    }
                }
            }
        } catch (Exception ex) {
            return;
        }

        if (existingColumns.isEmpty()) {
            return;
        }

        Map<String, String> additiveColumns = new LinkedHashMap<>();
        additiveColumns.put("colour", "VARCHAR(160)");
        additiveColumns.put("purity_karatage", "VARCHAR(200)");
        additiveColumns.put("is_gold", "BOOLEAN NOT NULL DEFAULT FALSE");
        additiveColumns.put("design_details", "TEXT");
        additiveColumns.put("dimensions", "VARCHAR(255)");
        additiveColumns.put("weight", "VARCHAR(80)");
        additiveColumns.put("style_characteristics", "VARCHAR(255)");
        additiveColumns.put("care_instructions", "TEXT");
        additiveColumns.put("collection_tag", "VARCHAR(32) NOT NULL DEFAULT 'BEST_SELLER'");
        additiveColumns.put("illustrative_specification", "BOOLEAN NOT NULL DEFAULT TRUE");

        for (Map.Entry<String, String> entry : additiveColumns.entrySet()) {
            if (!existingColumns.contains(entry.getKey())) {
                jdbc.execute("ALTER TABLE products ADD COLUMN " + entry.getKey() + " " + entry.getValue());
            }
        }
    }
}
