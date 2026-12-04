-- Required when the database schema is managed outside Hibernate.
ALTER TABLE limit_application
    ADD COLUMN basis_order_id BIGINT NULL,
    ADD CONSTRAINT fk_limit_application_basis_order
        FOREIGN KEY (basis_order_id) REFERENCES orders(id);
