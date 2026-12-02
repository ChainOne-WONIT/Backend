-- Run against the intended application schema before using bank operations APIs.
-- Existing logs stay unclassified (NULL); do not infer target types from target_id alone.
SET @target_type_exists = (
    SELECT COUNT(*) FROM information_schema.columns
    WHERE table_schema = DATABASE() AND table_name = 'log' AND column_name = 'target_type'
);
SET @target_type_ddl = IF(@target_type_exists = 0,
    'ALTER TABLE `log` ADD COLUMN `target_type` VARCHAR(50) NULL AFTER `target_id`',
    'SELECT ''log.target_type already exists'' AS migration_status');
PREPARE target_type_statement FROM @target_type_ddl;
EXECUTE target_type_statement;
DEALLOCATE PREPARE target_type_statement;
