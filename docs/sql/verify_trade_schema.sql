-- Read-only inventory. Run after selecting team2_chainone.
SELECT DATABASE() AS selected_schema;

SELECT t.table_name
FROM information_schema.tables t
WHERE t.table_schema = DATABASE()
  AND t.table_name IN ('credit_info', 'orders', 'deliveries', 'order_payments')
ORDER BY t.table_name;

SELECT c.table_name, c.ordinal_position, c.column_name, c.column_type,
       c.is_nullable, c.column_key, c.extra
FROM information_schema.columns c
WHERE c.table_schema = DATABASE()
  AND c.table_name IN ('credit_info', 'orders', 'deliveries', 'order_payments')
ORDER BY c.table_name, c.ordinal_position;

SELECT k.table_name, k.column_name, k.constraint_name,
       k.referenced_table_schema, k.referenced_table_name, k.referenced_column_name
FROM information_schema.key_column_usage k
WHERE k.table_schema = DATABASE()
  AND k.table_name IN ('credit_info', 'orders', 'deliveries', 'order_payments')
  AND k.referenced_table_name IS NOT NULL
ORDER BY k.table_name, k.constraint_name, k.ordinal_position;

SELECT 'credit_info' AS tbl, COUNT(*) AS rows_count FROM credit_info
UNION ALL SELECT 'orders', COUNT(*) FROM orders
UNION ALL SELECT 'deliveries', COUNT(*) FROM deliveries
UNION ALL SELECT 'order_payments', COUNT(*) FROM order_payments;

-- Primary-key columns must match the backend @Id mappings:
-- credit_info.credit_info_id, orders.order_id, deliveries.delivery_id,
-- order_payments.order_payments_id. Any other name or a missing row blocks deployment.
SELECT k.table_name, k.column_name,
       CASE CONCAT(k.table_name, '.', k.column_name)
           WHEN 'credit_info.credit_info_id' THEN 'OK'
           WHEN 'orders.order_id' THEN 'OK'
           WHEN 'deliveries.delivery_id' THEN 'OK'
           WHEN 'order_payments.order_payments_id' THEN 'OK'
           ELSE 'MISMATCH'
       END AS mapping_check
FROM information_schema.key_column_usage k
WHERE k.table_schema = DATABASE()
  AND k.table_name IN ('credit_info', 'orders', 'deliveries', 'order_payments')
  AND k.constraint_name = 'PRIMARY'
ORDER BY k.table_name;
