-- MySQL native ENUM does not gain a new value from Hibernate ddl-auto=update.
-- Run once for databases created before REVIEWING was added to LimitApplicationStatus.
ALTER TABLE limit_application
    MODIFY COLUMN status ENUM(
        'SUBMITTED',
        'REVIEWING',
        'PENDING_GUARANTEE',
        'BANK_REJECTED',
        'GUARANTEE_REJECTED',
        'APPROVED'
    ) NOT NULL;
