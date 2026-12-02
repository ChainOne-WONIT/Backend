# MySQL schema changes for employee review

The application uses `spring.jpa.hibernate.ddl-auto=update`, which does not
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

If `application_number` already exists but has missing values (for example,
after a partial Hibernate update), do not rerun the `ADD COLUMN` statement.
Backfill the existing column first, then apply the final `ALTER TABLE` from
`20261201_add_limit_application_number.sql`. MySQL DDL commits implicitly, so
do not assume a transaction will roll back a partially applied schema change.

## Bank operations account unlock (#33)

For an existing MySQL schema, apply `20261202_allow_additional_log_action_types.sql`
before using the unlock API. It converts an ENUM `log.action_type` to
`VARCHAR(255)` if needed. It also expands existing Hibernate CHECK constraints
for the legacy action and target allowlists to accept `UNLOCK` and
`COMPANY_ACCOUNT`. Existing audit values and other constraints are preserved.
Apply the stage 1 `20261202_add_log_target_type.sql` first if that column is
missing. If the earlier ENUM-only script has already been applied, rerun this
version to migrate the CHECK constraints.
