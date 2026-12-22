package com.jewelwise.config;

import jakarta.annotation.PostConstruct;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Verifies required e-commerce tables and additive columns at startup without dropping
 * or altering existing product catalogue rows, orders, accounts, or notifications.
 * When Flyway is active (spring.flyway.enabled=true), Flyway is the authoritative DDL owner
 * and SchemaInitializer strictly runs read-only schema compatibility verification.
 */
@Component("schemaInitializer")
public class SchemaInitializer {

    private static final Logger log = LoggerFactory.getLogger(SchemaInitializer.class);

    private static final List<String> REQUIRED_TABLES = List.of(
            "categories", "materials", "outfits", "usage_types",
            "products", "product_materials", "product_outfits", "product_usage_types",
            "carts", "cart_items", "orders", "order_items",
            "payments", "users", "user_sessions", "order_status_history", "notifications"
    );

    private static final Map<String, List<String>> REQUIRED_COLUMNS = Map.of(
            "products", List.of(
                    "colour", "purity_karatage", "is_gold", "design_details",
                    "dimensions", "weight", "style_characteristics", "care_instructions",
                    "collection_tag", "illustrative_specification", "stock_quantity"
            ),
            "orders", List.of("user_id", "tracking_note", "updated_by")
    );

    private final JdbcTemplate jdbc;
    private final boolean enabled;
    private final boolean verifyOnly;
    private final boolean flywayEnabled;

    public SchemaInitializer(JdbcTemplate jdbc, boolean enabled, boolean verifyOnly) {
        this(jdbc, enabled, verifyOnly, false);
    }

    @Autowired
    public SchemaInitializer(
            JdbcTemplate jdbc,
            @Value("${app.schema.initializer.enabled:${APP_SCHEMA_INITIALIZER_ENABLED:true}}") boolean enabled,
            @Value("${app.schema.initializer.verify-only:${APP_SCHEMA_VERIFY_ONLY:false}}") boolean verifyOnly,
            @Value("${spring.flyway.enabled:${FLYWAY_ENABLED:true}}") boolean flywayEnabled
    ) {
        this.jdbc = jdbc;
        this.enabled = enabled;
        this.verifyOnly = verifyOnly;
        this.flywayEnabled = flywayEnabled;
    }

    @PostConstruct
    public void ensureEcommerceTables() {
        if (!enabled) {
            log.info("SchemaInitializer is disabled (app.schema.initializer.enabled=false).");
            return;
        }

        if (verifyOnly || flywayEnabled) {
            log.info("SchemaInitializer running in verify-only mode ({}).",
                    flywayEnabled ? "Flyway manages DDL" : "verify-only=true");
            verifyRequiredSchemaPresent();
            return;
        }

        ensureTableColumns("products", additiveProductColumns());

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS users (
                  user_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  full_name VARCHAR(120) NOT NULL,
                  email VARCHAR(160) NOT NULL UNIQUE,
                  phone VARCHAR(20),
                  password_hash VARCHAR(255) NOT NULL,
                  role VARCHAR(20) NOT NULL DEFAULT 'CUSTOMER',
                  default_address TEXT,
                  city VARCHAR(80),
                  state VARCHAR(80),
                  pincode VARCHAR(12),
                  preferred_material VARCHAR(60),
                  preferred_category VARCHAR(40),
                  preferred_outfit VARCHAR(60),
                  preferred_type VARCHAR(60),
                  preferred_budget DECIMAL(10,2),
                  is_active BOOLEAN NOT NULL DEFAULT TRUE,
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS user_sessions (
                  session_id VARCHAR(64) PRIMARY KEY,
                  user_id BIGINT NOT NULL,
                  token_hash VARCHAR(128) NOT NULL UNIQUE,
                  role VARCHAR(20) NOT NULL,
                  expires_at TIMESTAMP NOT NULL,
                  revoked BOOLEAN NOT NULL DEFAULT FALSE,
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);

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
                  user_id BIGINT NULL,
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
                  tracking_note VARCHAR(255),
                  updated_by VARCHAR(120),
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
                  updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);

        ensureTableColumns("orders", additiveOrderColumns());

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

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS order_status_history (
                  history_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  order_id VARCHAR(32) NOT NULL,
                  previous_status VARCHAR(32),
                  new_status VARCHAR(32) NOT NULL,
                  note VARCHAR(255),
                  changed_by VARCHAR(120),
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);

        jdbc.execute("""
                CREATE TABLE IF NOT EXISTS notifications (
                  notification_id BIGINT AUTO_INCREMENT PRIMARY KEY,
                  user_id BIGINT NOT NULL,
                  order_id VARCHAR(32),
                  title VARCHAR(160) NOT NULL,
                  message TEXT NOT NULL,
                  type VARCHAR(40) NOT NULL DEFAULT 'ORDER_UPDATE',
                  is_read BOOLEAN NOT NULL DEFAULT FALSE,
                  created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
                )
                """);

        verifyRequiredSchemaPresent();
    }

    private void verifyRequiredSchemaPresent() {
        DataSource dataSource = jdbc.getDataSource();
        if (dataSource == null) {
            throw new IllegalStateException("JewelWise DataSource is null; cannot verify database schema.");
        }

        Set<String> existingTables = new HashSet<>();
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = conn.getCatalog();
            collectUserTables(meta, catalog, existingTables);
            if (existingTables.isEmpty() && catalog != null) {
                collectUserTables(meta, null, existingTables);
            }
        } catch (SQLException ex) {
            throw new IllegalStateException(
                    "Unable to inspect database metadata during JewelWise schema verification: " + ex.getMessage(), ex);
        }

        List<String> missingTables = new ArrayList<>();
        for (String table : REQUIRED_TABLES) {
            if (!existingTables.contains(table)) {
                missingTables.add(table);
            }
        }
        if (!missingTables.isEmpty()) {
            throw new IllegalStateException(
                    "Incompatible or incomplete JewelWise database schema. Missing tables: "
                            + String.join(", ", missingTables)
                            + ". Ensure Flyway migrations (V1-V3) are enabled or inspect database state using database/migrations/verify_existing_db_before_flyway.sql.");
        }

        List<String> missingColumns = new ArrayList<>();
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = conn.getCatalog();
            for (Map.Entry<String, List<String>> entry : REQUIRED_COLUMNS.entrySet()) {
                Set<String> cols = inspectColumns(meta, catalog, entry.getKey());
                for (String requiredCol : entry.getValue()) {
                    if (!cols.contains(requiredCol)) {
                        missingColumns.add(entry.getKey() + "." + requiredCol);
                    }
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException(
                    "Unable to inspect database columns during JewelWise schema verification: " + ex.getMessage(), ex);
        }

        if (!missingColumns.isEmpty()) {
            throw new IllegalStateException(
                    "Incompatible or incomplete JewelWise database schema. Missing columns: "
                            + String.join(", ", missingColumns)
                            + ". Ensure Flyway migrations (V1-V3) completed cleanly.");
        }
    }

    private Set<String> inspectColumns(DatabaseMetaData meta, String catalog, String tableName) throws SQLException {
        Set<String> existingColumns = new HashSet<>();
        for (String tableCandidate : new String[]{tableName.toLowerCase(Locale.ROOT), tableName.toUpperCase(Locale.ROOT)}) {
            try (ResultSet rs = meta.getColumns(catalog, null, tableCandidate, null)) {
                while (rs.next()) {
                    String col = rs.getString("COLUMN_NAME");
                    if (col != null) {
                        existingColumns.add(col.toLowerCase(Locale.ROOT));
                    }
                }
            }
        }
        return existingColumns;
    }

    private void collectUserTables(DatabaseMetaData meta, String catalog, Set<String> out) throws SQLException {
        try (ResultSet rs = meta.getTables(catalog, null, "%", new String[]{"TABLE", "BASE TABLE"})) {
            while (rs.next()) {
                String schema = rs.getString("TABLE_SCHEM");
                if (schema != null) {
                    String upperSchema = schema.toUpperCase(Locale.ROOT);
                    if ("INFORMATION_SCHEMA".equals(upperSchema)
                            || "PG_CATALOG".equals(upperSchema)
                            || "SYS".equals(upperSchema)) {
                        continue;
                    }
                }
                String name = rs.getString("TABLE_NAME");
                if (name != null) {
                    out.add(name.toLowerCase(Locale.ROOT));
                }
            }
        }
    }

    private Map<String, String> additiveProductColumns() {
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
        additiveColumns.put("stock_quantity", "INT NOT NULL DEFAULT 25");
        return additiveColumns;
    }

    private Map<String, String> additiveOrderColumns() {
        Map<String, String> additiveColumns = new LinkedHashMap<>();
        additiveColumns.put("user_id", "BIGINT NULL");
        additiveColumns.put("tracking_note", "VARCHAR(255)");
        additiveColumns.put("updated_by", "VARCHAR(120)");
        return additiveColumns;
    }

    /**
     * Adds missing columns safely to an existing table across MySQL and H2.
     */
    private void ensureTableColumns(String tableName, Map<String, String> additiveColumns) {
        DataSource dataSource = jdbc.getDataSource();
        if (dataSource == null) return;

        Set<String> existingColumns = new HashSet<>();
        try (Connection conn = dataSource.getConnection()) {
            DatabaseMetaData meta = conn.getMetaData();
            String catalog = conn.getCatalog();
            for (String tableCandidate : new String[]{tableName.toLowerCase(Locale.ROOT), tableName.toUpperCase(Locale.ROOT)}) {
                try (ResultSet rs = meta.getColumns(catalog, null, tableCandidate, null)) {
                    while (rs.next()) {
                        String col = rs.getString("COLUMN_NAME");
                        if (col != null) {
                            existingColumns.add(col.toLowerCase(Locale.ROOT));
                        }
                    }
                }
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Failed to inspect columns for table '" + tableName + "': " + ex.getMessage(), ex);
        }

        if (existingColumns.isEmpty()) {
            log.warn("Table '{}' was not found when checking additive columns; ensure Flyway V1 migration ran.", tableName);
            return;
        }

        for (Map.Entry<String, String> entry : additiveColumns.entrySet()) {
            if (!existingColumns.contains(entry.getKey())) {
                jdbc.execute("ALTER TABLE " + tableName + " ADD COLUMN " + entry.getKey() + " " + entry.getValue());
            }
        }
    }
}
