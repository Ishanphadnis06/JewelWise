-- JewelWise Pre-Flyway Upgrade Compatibility & Inventory Verification Script (Read-Only)
-- Run BEFORE enabling Flyway on a pre-existing MySQL database to confirm schema compatibility
-- and verify existing catalogue, orders, accounts, and notifications will be preserved.

SELECT TABLE_NAME, TABLE_ROWS
FROM INFORMATION_SCHEMA.TABLES
WHERE TABLE_SCHEMA = DATABASE()
ORDER BY TABLE_NAME;

SELECT
  (SELECT COUNT(*) FROM categories) AS category_count,
  (SELECT COUNT(*) FROM products) AS product_count,
  (SELECT COUNT(*) FROM products WHERE is_available = TRUE) AS active_product_count,
  (SELECT COUNT(*) FROM orders) AS existing_order_count,
  (SELECT COUNT(*) FROM payments) AS existing_payment_count;

-- Check which additive Batch 1 / Batch 2 columns already exist on products & orders
SELECT TABLE_NAME, COLUMN_NAME, COLUMN_TYPE, IS_NULLABLE, COLUMN_DEFAULT
FROM INFORMATION_SCHEMA.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME IN ('products', 'orders', 'users', 'notifications', 'order_status_history')
ORDER BY TABLE_NAME, ORDINAL_POSITION;

-- Check whether Flyway history already exists
SELECT COUNT(*) AS flyway_history_table_exists
FROM INFORMATION_SCHEMA.TABLES
WHERE TABLE_SCHEMA = DATABASE() AND TABLE_NAME = 'flyway_schema_history';
