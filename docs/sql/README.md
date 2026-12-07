# MySQL schema changes for employee review

The application uses `spring.jpa.hibernate.ddl-auto=none` after the dual-DB
split. Earlier versions used `update`, which did not
backfill existing rows or reliably expand a native MySQL `ENUM`. Apply these
one-time SQL changes **before** starting the application version that contains
`LimitApplication.applicationNumber` and `LimitApplicationStatus.REVIEWING`.

1. Stop application writes and back up the target database.
2. Inspect the existing schema:

   ```sql
   SHOW COLUMNS FROM limit_application LIKE 'application_number';
   SHOW COLUMNS FROM limit_application LIKE 'status';
   SELECT COUNT(*) FROM limit_application;
   ```

3. If `application_number` does not exist, run
   `20261201_add_limit_application_number.sql` **once**. It adds a nullable
   column, fills existing rows with distinct UUID-based numbers, and only then
   applies `NOT NULL` and the unique constraint.
4. If the `status` column does not include `REVIEWING`, run
   `20261201_add_reviewing_status.sql` **once**.
5. Verify the result before starting the new application:

   ```sql
   SELECT COUNT(*) AS missing_numbers
   FROM limit_application
   WHERE application_number IS NULL OR application_number = '';

   SELECT application_number, COUNT(*) AS duplicates
   FROM limit_application
   GROUP BY application_number
   HAVING COUNT(*) > 1;

   SHOW COLUMNS FROM limit_application LIKE 'application_number';
   SHOW COLUMNS FROM limit_application LIKE 'status';
   SHOW INDEX FROM limit_application WHERE Key_name = 'uk_limit_application_number';
   ```

   The first two queries must return zero and no rows, respectively. Confirm
   `application_number` is `NOT NULL` with a unique index, and `status` includes
   `REVIEWING`.

## log action types for bank-common messages and notices (#27)

Before starting the version that contains `LogActionType.NOTICE` and
`LogActionType.READ_MESSAGE`, check the column and run
`20261202_add_log_message_action_types.sql` **once** if those values are missing:

```sql
SHOW COLUMNS FROM log LIKE 'action_type';
```

The same file shows how to insert a notice row until a notice registration
API exists.

## Partially applied limit application number

If `application_number` already exists but has missing values (for example,
after a partial Hibernate update), do not rerun the `ADD COLUMN` statement.
Backfill the existing column first, then apply the final `ALTER TABLE` from
`20261201_add_limit_application_number.sql`. MySQL DDL commits implicitly, so
do not assume a transaction will roll back a partially applied schema change.

For the review list's `excludeReason` field, run
`20261203_add_limit_application_exclude_reason.sql` once if the column is absent.
For the review detail's basis order, run
`20261203_add_limit_application_basis_order.sql` once if `basis_order_id` is absent.
Existing rejected applications have no stored reason and return `null` until
their reasons are backfilled. Apply this SQL before deploying code that reads
the new column.

## Dual DB split (#58)

Follow `dual-db-rollout.md` for the observed state, review checkpoints, and
order of changes. The four empty trade tables have already been created in
`team2_chainone`; `20261204_create_trade_tables.sql` is retained as an audit
record and must not be rerun. The follow-up `base_date` column and RDS foreign
key removal have not been applied as part of this branch.
