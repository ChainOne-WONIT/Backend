-- Read-only check immediately before creating the four trade tables.
SELECT DATABASE() AS selected_schema;

SELECT table_schema, table_name
FROM information_schema.tables
WHERE table_schema IN ('team2_chainone', 'team2_chainone_dev')
  AND table_name IN ('credit_info', 'orders', 'deliveries', 'order_payments')
ORDER BY table_schema, table_name;

SELECT 'credit_info' AS tbl, COUNT(*) AS rows_count FROM team2_chainone_dev.credit_info
UNION ALL SELECT 'orders', COUNT(*) FROM team2_chainone_dev.orders
UNION ALL SELECT 'deliveries', COUNT(*) FROM team2_chainone_dev.deliveries
UNION ALL SELECT 'order_payments', COUNT(*) FROM team2_chainone_dev.order_payments;
