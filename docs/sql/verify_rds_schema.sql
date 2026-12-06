-- Read-only inventory. Run after selecting chainone_service through the RDS tunnel.
SELECT DATABASE() AS selected_schema;

SELECT t.table_name
FROM information_schema.tables t
WHERE t.table_schema = DATABASE()
  AND t.table_name IN ('company', 'limit_application', 'loan', 'loan_repayment',
                       'credit_info', 'orders', 'deliveries', 'order_payments')
ORDER BY t.table_name;

SELECT c.table_name, c.ordinal_position, c.column_name, c.column_type,
       c.is_nullable, c.column_key, c.extra
FROM information_schema.columns c
WHERE c.table_schema = DATABASE()
  AND c.table_name IN ('company', 'limit_application', 'loan', 'loan_repayment')
ORDER BY c.table_name, c.ordinal_position;

SELECT k.table_name, k.column_name, k.constraint_name,
       k.referenced_table_schema, k.referenced_table_name, k.referenced_column_name
FROM information_schema.key_column_usage k
WHERE k.table_schema = DATABASE()
  AND (k.table_name IN ('limit_application', 'loan', 'loan_repayment')
       OR k.referenced_table_name IN ('credit_info', 'orders', 'order_payments'))
  AND k.referenced_table_name IS NOT NULL
ORDER BY k.table_name, k.constraint_name, k.ordinal_position;
