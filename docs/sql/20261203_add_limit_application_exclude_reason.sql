-- Required when the database schema is managed outside Hibernate.
-- Existing rejected applications have no stored reason and will return null.
ALTER TABLE limit_application
    ADD COLUMN exclude_reason VARCHAR(500) NULL;
