-- Read-only check immediately before the shared RDS migration.
SELECT DATABASE() AS selected_schema;

SELECT 'credit_info' AS tbl, COUNT(*) AS rows_count FROM chainone_service.credit_info
UNION ALL SELECT 'orders', COUNT(*) FROM chainone_service.orders
UNION ALL SELECT 'deliveries', COUNT(*) FROM chainone_service.deliveries
UNION ALL SELECT 'order_payments', COUNT(*) FROM chainone_service.order_payments
UNION ALL SELECT 'limit_application', COUNT(*) FROM chainone_service.limit_application
UNION ALL SELECT 'loan', COUNT(*) FROM chainone_service.loan
UNION ALL SELECT 'loan_repayment', COUNT(*) FROM chainone_service.loan_repayment;

SELECT table_name, column_name, constraint_name, referenced_table_name
FROM information_schema.key_column_usage
WHERE table_schema = 'chainone_service'
  AND (table_name = 'limit_application' AND column_name IN ('credit_info_id', 'basis_order_id')
       OR table_name = 'loan' AND column_name = 'order_id'
       OR table_name = 'loan_repayment' AND column_name = 'order_payment_id')
  AND referenced_table_name IS NOT NULL
ORDER BY table_name, column_name;
