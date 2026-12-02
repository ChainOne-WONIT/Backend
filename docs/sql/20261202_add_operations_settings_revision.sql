-- Run after the stage 3 audit-log migration.
CREATE TABLE IF NOT EXISTS operations_settings_revision (
    id BIGINT NOT NULL AUTO_INCREMENT PRIMARY KEY,
    created_at DATETIME(6),
    updated_at DATETIME(6),
    settings_json LONGTEXT NOT NULL
);

-- MySQL may have a generated action_type allowlist, or a legacy allowlist
-- expanded with OR by stage 3. Only extend those single-column checks.
SELECT GROUP_CONCAT(CONCAT('DROP CHECK `', REPLACE(tc.constraint_name, '`', '``'),
    '`, ADD CHECK ((', cc.check_clause, ') OR action_type = ''SETTINGS_UPDATE'')')
    SEPARATOR ', ') INTO @settings_checks
FROM information_schema.table_constraints tc
JOIN information_schema.check_constraints cc
  ON tc.constraint_schema = cc.constraint_schema AND tc.constraint_name = cc.constraint_name
WHERE tc.table_schema = DATABASE() AND tc.table_name = 'log'
  AND tc.constraint_type = 'CHECK' AND tc.enforced = 'YES'
  AND REGEXP_LIKE(LOWER(REGEXP_REPLACE(
      REGEXP_REPLACE(cc.check_clause, '(?<=[(,=])[[:space:]]*_[[:alnum:]]+', ''),
      '[[:space:]`(),]+', '')),
      '^action_typein(''(approve|reject|view_evaluation|unlock)'')+(oraction_type=''unlock'')?$');

SET @ddl = IF(@settings_checks IS NULL, 'SELECT 1', CONCAT('ALTER TABLE `log` ', @settings_checks));
PREPARE settings_ddl FROM @ddl;
EXECUTE settings_ddl;
DEALLOCATE PREPARE settings_ddl;
