-- JewelWise Controlled Recovery Script for Failed Flyway V2 Migration (MySQL 8.0+)
-- =====================================================================================
-- PURPOSE:
--   Safely inspects the existing `jewelwise` database and removes ONLY the failed
--   Flyway V2 attempt row (`version = '2' AND success = 0`) if and only if:
--     1. Existing `products` table contains at least 70 rows.
--     2. All 10 Batch 1 product specification columns exist.
--     3. A failed V2 row (`version = '2' AND success = 0`) is actually present.
--
-- SAFETY GUARANTEES:
--   * NEVER drops tables, truncates data, or deletes products/orders/users.
--   * NEVER deletes `flyway_schema_history` or removes V0 / V1 / V3 rows.
--   * NEVER marks V2 as `success = 1` artificially without running the repaired V2 SQL.
--   * Must ONLY be executed AFTER verifying a valid backup exists, e.g.:
--       C:\Users\ASUS\Desktop\JewelWise-PreStartup-Backup\jewelwise-before-startup-20261220-191015.sql
--
-- IF PRE-CHECK SHOWS MISSING TABLES OR CORRUPTED PRODUCTS, DO NOT RUN CLEANUP.
-- Restore from backup instead:
--   cmd /c "mysql -h 127.0.0.1 -P 3306 -u root -p jewelwise < C:\Users\ASUS\Desktop\JewelWise-PreStartup-Backup\jewelwise-before-startup-20261220-191015.sql"
-- =====================================================================================

SELECT DATABASE() AS active_database;

-- 1. Inspect current Flyway schema history before any change
SELECT installed_rank, version, description, type, script, checksum, success, installed_on
FROM flyway_schema_history
ORDER BY installed_rank;

-- 2. Inspect existing inventory and Batch 1 column presence (Read-Only Checks)
SELECT
  (SELECT COUNT(*) FROM products) AS existing_product_count,
  (SELECT COUNT(*) FROM products WHERE is_available = TRUE) AS active_product_count,
  (SELECT COUNT(*) FROM categories) AS category_count,
  (SELECT COUNT(*) FROM orders) AS existing_order_count,
  (SELECT COUNT(*) FROM payments) AS existing_payment_count;

SELECT COUNT(*) AS batch1_columns_present_count
FROM INFORMATION_SCHEMA.COLUMNS
WHERE TABLE_SCHEMA = DATABASE()
  AND TABLE_NAME = 'products'
  AND COLUMN_NAME IN (
    'colour', 'purity_karatage', 'is_gold', 'design_details', 'dimensions',
    'weight', 'style_characteristics', 'care_instructions', 'collection_tag',
    'illustrative_specification'
  );

-- 3. Guarded Removal of ONLY the failed V2 row (success = 0)
SET @jw_product_count := (SELECT COUNT(*) FROM products);
SET @jw_batch1_cols := (
  SELECT COUNT(*)
  FROM INFORMATION_SCHEMA.COLUMNS
  WHERE TABLE_SCHEMA = DATABASE()
    AND TABLE_NAME = 'products'
    AND COLUMN_NAME IN (
      'colour', 'purity_karatage', 'is_gold', 'design_details', 'dimensions',
      'weight', 'style_characteristics', 'care_instructions', 'collection_tag',
      'illustrative_specification'
    )
);
SET @jw_failed_v2 := (
  SELECT COUNT(*)
  FROM flyway_schema_history
  WHERE version = '2' AND success = 0
);

SET @jw_recovery_sql := IF(
  @jw_product_count >= 70 AND @jw_batch1_cols = 10 AND @jw_failed_v2 > 0,
  'DELETE FROM flyway_schema_history WHERE version = ''2'' AND success = 0',
  'SELECT ''NO_OP: Preconditions not met or no failed V2 row found. Review output above before proceeding.'' AS recovery_status'
);

PREPARE jw_recover_stmt FROM @jw_recovery_sql;
EXECUTE jw_recover_stmt;
DEALLOCATE PREPARE jw_recover_stmt;

-- 4. Confirm post-recovery Flyway history (V0 Baseline & V1 intact; V2 ready for real Flyway execution)
SELECT installed_rank, version, description, type, script, checksum, success, installed_on
FROM flyway_schema_history
ORDER BY installed_rank;
