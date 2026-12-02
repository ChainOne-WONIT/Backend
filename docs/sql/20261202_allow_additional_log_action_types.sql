-- Keep existing audit values while allowing UNLOCK and subsequent action types.
SET @log_action_is_enum = (
    SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'log'
      AND column_name = 'action_type' AND data_type = 'enum'
);
SET @log_action_ddl = IF(@log_action_is_enum = 1,
    'ALTER TABLE `log` MODIFY COLUMN action_type VARCHAR(255) NOT NULL',
    'SELECT ''log.action_type does not require ENUM conversion'' AS migration_status');
PREPARE log_action_statement FROM @log_action_ddl;
EXECUTE log_action_statement;
DEALLOCATE PREPARE log_action_statement;

-- Hibernate can use CHECK constraints on VARCHAR enum mappings.
-- Match the legacy allowlists by expression because their generated names vary.
SET @unlock_check_changes = (
    SELECT GROUP_CONCAT(
        CONCAT('DROP CHECK `', REPLACE(constraint_name, '`', '``'),
               '`, ADD CHECK ((', check_clause, ') OR ', added_condition, ')')
        ORDER BY constraint_name SEPARATOR ', '
    )
    FROM (
        SELECT tc.constraint_name, cc.check_clause, CASE
            WHEN normalized_clause IN ('target_typein''company_signup''', 'target_type=''company_signup''')
                THEN '`target_type` = ''COMPANY_ACCOUNT'''
            WHEN REGEXP_LIKE(normalized_clause,
                '^action_typein(''(approve|reject|view_evaluation)''){3}$')
                THEN '`action_type` = ''UNLOCK'''
        END AS added_condition
        FROM information_schema.table_constraints tc
        JOIN (
            SELECT constraint_schema, constraint_name, check_clause,
                   LOWER(REGEXP_REPLACE(
                       REGEXP_REPLACE(check_clause, '(?<=[(,=])[[:space:]]*_[[:alnum:]]+', ''),
                       '[[:space:]`(),]+', ''
                   )) AS normalized_clause
            FROM information_schema.check_constraints
            WHERE constraint_schema = DATABASE()
        ) cc ON cc.constraint_schema = tc.constraint_schema
            AND cc.constraint_name = tc.constraint_name
        WHERE tc.table_schema = DATABASE() AND tc.table_name = 'log'
          AND tc.constraint_type = 'CHECK' AND tc.enforced = 'YES'
    ) legacy_checks
    WHERE added_condition IS NOT NULL
);
SET @unlock_check_ddl = IF(@unlock_check_changes IS NULL,
    'SELECT ''No legacy log CHECK constraints require conversion'' AS migration_status',
    CONCAT('ALTER TABLE `log` ', @unlock_check_changes));
PREPARE unlock_check_statement FROM @unlock_check_ddl;
EXECUTE unlock_check_statement;
DEALLOCATE PREPARE unlock_check_statement;
