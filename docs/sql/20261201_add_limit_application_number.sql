-- For an existing MySQL schema, run once before starting the application with
-- the new LimitApplication mapping. The application must not write during migration.
ALTER TABLE limit_application
    ADD COLUMN application_number VARCHAR(35) NULL;

UPDATE limit_application
SET application_number = CONCAT('LA-', UPPER(REPLACE(UUID(), '-', '')))
WHERE application_number IS NULL OR application_number = '';

ALTER TABLE limit_application
    MODIFY COLUMN application_number VARCHAR(35) NOT NULL,
    ADD CONSTRAINT uk_limit_application_number UNIQUE (application_number);
