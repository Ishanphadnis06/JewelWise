-- Flyway Migration V3: Batch 2 Accounts, Sessions, Stock Inventory, Order Tracking & Notifications (MySQL 8.0+)
-- Safe & Additive: Never drops tables, truncates rows, or embeds hardcoded credentials.
-- Uses Flyway-compatible prepared statements (no DELIMITER client directives).

-- 1. Inventory stock tracking on products (defaults existing products to 25 units)
SET @jw_col_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'products' AND COLUMN_NAME = 'stock_quantity'
);
SET @jw_ddl := IF(@jw_col_exists = 0, 'ALTER TABLE `products` ADD COLUMN `stock_quantity` INT NOT NULL DEFAULT 25 AFTER `is_available`', 'SELECT 1');
PREPARE jw_stmt FROM @jw_ddl;
EXECUTE jw_stmt;
DEALLOCATE PREPARE jw_stmt;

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

-- 4. Order linkage to optional customer account & tracking notes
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

SET @jw_col_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'user_id'
);
SET @jw_ddl := IF(@jw_col_exists = 0, 'ALTER TABLE `orders` ADD COLUMN `user_id` BIGINT NULL AFTER `cart_token`', 'SELECT 1');
PREPARE jw_stmt FROM @jw_ddl;
EXECUTE jw_stmt;
DEALLOCATE PREPARE jw_stmt;

SET @jw_col_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'tracking_note'
);
SET @jw_ddl := IF(@jw_col_exists = 0, 'ALTER TABLE `orders` ADD COLUMN `tracking_note` VARCHAR(255) NULL AFTER `payment_note`', 'SELECT 1');
PREPARE jw_stmt FROM @jw_ddl;
EXECUTE jw_stmt;
DEALLOCATE PREPARE jw_stmt;

SET @jw_col_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND COLUMN_NAME = 'updated_by'
);
SET @jw_ddl := IF(@jw_col_exists = 0, 'ALTER TABLE `orders` ADD COLUMN `updated_by` VARCHAR(120) NULL AFTER `tracking_note`', 'SELECT 1');
PREPARE jw_stmt FROM @jw_ddl;
EXECUTE jw_stmt;
DEALLOCATE PREPARE jw_stmt;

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

-- 7. Supporting performance indexes (created only if absent)
SET @jw_idx_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'orders' AND INDEX_NAME = 'idx_orders_user_id'
);
SET @jw_ddl := IF(@jw_idx_exists = 0, 'CREATE INDEX `idx_orders_user_id` ON `orders` (`user_id`, `created_at`)', 'SELECT 1');
PREPARE jw_stmt FROM @jw_ddl;
EXECUTE jw_stmt;
DEALLOCATE PREPARE jw_stmt;

SET @jw_idx_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'user_sessions' AND INDEX_NAME = 'idx_user_sessions_user'
);
SET @jw_ddl := IF(@jw_idx_exists = 0, 'CREATE INDEX `idx_user_sessions_user` ON `user_sessions` (`user_id`)', 'SELECT 1');
PREPARE jw_stmt FROM @jw_ddl;
EXECUTE jw_stmt;
DEALLOCATE PREPARE jw_stmt;

SET @jw_idx_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'order_status_history' AND INDEX_NAME = 'idx_order_history_order'
);
SET @jw_ddl := IF(@jw_idx_exists = 0, 'CREATE INDEX `idx_order_history_order` ON `order_status_history` (`order_id`, `created_at`)', 'SELECT 1');
PREPARE jw_stmt FROM @jw_ddl;
EXECUTE jw_stmt;
DEALLOCATE PREPARE jw_stmt;

SET @jw_idx_exists := (
  SELECT COUNT(*) FROM INFORMATION_SCHEMA.STATISTICS
  WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'notifications' AND INDEX_NAME = 'idx_notifications_user_read'
);
SET @jw_ddl := IF(@jw_idx_exists = 0, 'CREATE INDEX `idx_notifications_user_read` ON `notifications` (`user_id`, `is_read`, `created_at`)', 'SELECT 1');
PREPARE jw_stmt FROM @jw_ddl;
EXECUTE jw_stmt;
DEALLOCATE PREPARE jw_stmt;
