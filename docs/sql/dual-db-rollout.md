# Development DB split: rollout plan

This is a review plan. Both databases are shared. The data owner has authorized
preparing empty trade tables now and plans to handle data separation later.
The RDS foreign-key migration and dual-DB deployment are separate later stages.

## Observed state (2026-12-06)

- `team2_chainone`: the four empty trade tables were created on 2026-12-06
  by the team member using `20261204_create_trade_tables.sql`; all ten DDL
  statements returned `Query OK`. Post-creation verification found all four
  tables, expected columns, three intra-trade foreign keys, no company foreign
  key, and zero rows in every new table.
- Latest `main` reads `credit_info.base_date`, which is absent from the copied
  table. Its current primary-key mappings also differ from the trade schema;
  align the backend model before deployment.
- `team2_chainone_dev`: on 2026-12-06, `credit_info` had 908 rows; the other
  three trade tables had zero. Whether those 908 rows belong in the target
  schema and whether their `company_id` values match RDS companies is unknown.
- `chainone_service`: `credit_info`, `orders`, `deliveries`, `order_payments`,
  `limit_application`, `loan`, and `loan_repayment` each have zero rows.
- `chainone_service` still has foreign keys from `limit_application`, `loan`,
  and `loan_repayment` to its old trade tables.
- The `feat/58-dual-db` backend uses separate RDS and trade persistence units,
  disables automatic DDL, and has passed 379 local tests including a two-DB
  H2 storage and read integration test. No RDS foreign-key or Kubernetes
  changes have been made by this work.

## Review and apply in this order

1. Completed: the team member confirmed the backup and ran
   `20261204_create_trade_tables.sql` against the server-PC MySQL instance.
   It copied structures only; no rows or company foreign keys were copied.
2. Completed: `verify_trade_schema.sql` confirmed that the four target tables
   are empty, have expected columns and internal foreign keys, and have no
   `company` foreign keys.
3. Before the app switch, check the trade schema and apply
   `20261206_add_trade_credit_base_date.sql` after coordinating the change.
4. Later, after the data owner resolves the 908 `credit_info` rows and the
   app switch is scheduled, re-run `preflight_rds.sql`. Review and run
   `20261206_remove_rds_trade_fks.sql` on the RDS instance.
   It removes four cross-database foreign keys. It leaves the old empty RDS
   trade tables in place for a separate cleanup decision.
5. Update the `dual-dev-trade-env` Secret so `TRADE_DB_URL` points to
   `jdbc:mysql://ap.loclx.io:12312/team2_chainone?sslMode=REQUIRED`.
   Configure the Deployment with existing RDS `DB_*` and new `TRADE_DB_*`
   variables. The backend Deployment manifests are not in this repository.
6. Deploy the dual-DB backend and verify startup and representative read/write
   API paths. Check that new trade rows land in `team2_chainone` and service
   rows land in `chainone_service`. Investigate any partial cross-DB write,
   because the two local transaction managers do not create one atomic
   transaction across both databases.

Do not run any DDL script as a quick connectivity test. MySQL DDL commits
implicitly and a partially applied script must be repaired statement by
statement.
