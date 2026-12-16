-- JewelWise Batch 2 Safe Additive Database Migration (MySQL 8.0+)
-- Adds Product Inventory Stock, Customer/Admin Accounts, Sessions, Order Tracking History, and Persistent Notifications.
-- Preserves all 70 existing products, existing carts, existing orders, and existing payment records.
-- NO DROP TABLE, NO TRUNCATE, NO DELETE, NO HARDCODED ADMIN PASSWORDS.

USE jewelwise;

DROP PROCEDURE IF EXISTS sp_jewelwise_add_column_if_missing;
DROP PROCEDURE IF EXISTS sp_jewelwise_add_index_if_missing;

DELIMITER $$
CREATE PROCEDURE sp_jewelwise_add_column_if_missing(
    IN p_table VARCHAR(64),
    IN p_column VARCHAR(64),
    IN p_definition VARCHAR(255)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.COLUMNS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND COLUMN_NAME = p_column
    ) THEN
        SET @ddl = CONCAT('ALTER TABLE `', p_table, '` ADD COLUMN `', p_column, '` ', p_definition);
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$

CREATE PROCEDURE sp_jewelwise_add_index_if_missing(
    IN p_table VARCHAR(64),
    IN p_index VARCHAR(64),
    IN p_columns VARCHAR(255)
)
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM INFORMATION_SCHEMA.STATISTICS
        WHERE TABLE_SCHEMA = DATABASE()
          AND TABLE_NAME = p_table
          AND INDEX_NAME = p_index
    ) THEN
        SET @ddl = CONCAT('CREATE INDEX `', p_index, '` ON `', p_table, '` (', p_columns, ')');
        PREPARE stmt FROM @ddl;
        EXECUTE stmt;
        DEALLOCATE PREPARE stmt;
    END IF;
END$$
DELIMITER ;

-- 1. Inventory stock tracking on products (defaults all 70 existing products to 25 units)
CALL sp_jewelwise_add_column_if_missing('products', 'stock_quantity', 'INT NOT NULL DEFAULT 25 AFTER is_available');

-- 2. Customer & Admin accounts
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
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

-- 3. Revocable server-side session tokens (SHA-256 token hash stored, never plaintext)
CREATE TABLE IF NOT EXISTS user_sessions (
    session_id VARCHAR(64) PRIMARY KEY,
    user_id BIGINT NOT NULL,
    token_hash VARCHAR(128) NOT NULL UNIQUE,
    role VARCHAR(20) NOT NULL,
    expires_at TIMESTAMP NOT NULL,
    revoked BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_session_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);

-- 4. Order linkage to optional customer account & tracking notes (existing guest orders stay intact with user_id = NULL)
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
    updated_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP ON UPDATE CURRENT_TIMESTAMP
);

CALL sp_jewelwise_add_column_if_missing('orders', 'user_id', 'BIGINT NULL AFTER cart_token');
CALL sp_jewelwise_add_column_if_missing('orders', 'tracking_note', 'VARCHAR(255) NULL AFTER payment_note');
CALL sp_jewelwise_add_column_if_missing('orders', 'updated_by', 'VARCHAR(120) NULL AFTER tracking_note');

-- 5. Order status & delivery timeline history
CREATE TABLE IF NOT EXISTS order_status_history (
    history_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    order_id VARCHAR(32) NOT NULL,
    previous_status VARCHAR(32),
    new_status VARCHAR(32) NOT NULL,
    note VARCHAR(255),
    changed_by VARCHAR(120),
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP
);

-- 6. Persistent customer in-app notifications
CREATE TABLE IF NOT EXISTS notifications (
    notification_id BIGINT AUTO_INCREMENT PRIMARY KEY,
    user_id BIGINT NOT NULL,
    order_id VARCHAR(32) NULL,
    title VARCHAR(160) NOT NULL,
    message TEXT NOT NULL,
    type VARCHAR(40) NOT NULL DEFAULT 'ORDER_UPDATE',
    is_read BOOLEAN NOT NULL DEFAULT FALSE,
    created_at TIMESTAMP DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_notification_user FOREIGN KEY (user_id) REFERENCES users(user_id) ON DELETE CASCADE
);

CALL sp_jewelwise_add_index_if_missing('orders', 'idx_orders_user_id', 'user_id, created_at');
CALL sp_jewelwise_add_index_if_missing('user_sessions', 'idx_user_sessions_user', 'user_id');
CALL sp_jewelwise_add_index_if_missing('order_status_history', 'idx_order_history_order', 'order_id, created_at');
CALL sp_jewelwise_add_index_if_missing('notifications', 'idx_notifications_user_read', 'user_id, is_read, created_at');

DROP PROCEDURE IF EXISTS sp_jewelwise_add_column_if_missing;
DROP PROCEDURE IF EXISTS sp_jewelwise_add_index_if_missing;
