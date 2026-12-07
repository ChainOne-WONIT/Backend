-- STAGE 1 ONLY: create four empty trade tables in team2_chainone.
-- On 2026-12-06 team2_chainone_dev.credit_info had 908 rows. None are copied.
-- The data owner will handle data separation later. Do not change RDS foreign
-- keys, Kubernetes Secrets, or the backend Deployment as part of this stage.
-- Review the backup and recheck that the four destination tables are absent.
-- CREATE TABLE LIKE copies columns and indexes, but not foreign keys or rows.
-- Run only once. If a statement fails, inspect the partial schema before retrying.

CREATE TABLE team2_chainone.credit_info LIKE team2_chainone_dev.credit_info;
CREATE TABLE team2_chainone.orders LIKE team2_chainone_dev.orders;
CREATE TABLE team2_chainone.deliveries LIKE team2_chainone_dev.deliveries;
CREATE TABLE team2_chainone.order_payments LIKE team2_chainone_dev.order_payments;

-- Columns required by the current JPA model but absent from the source tables.
ALTER TABLE team2_chainone.orders
    MODIFY COLUMN quantity decimal(19,2) NOT NULL,
    ADD COLUMN fully_paid_at datetime(6) NULL,
    ADD COLUMN updated_at datetime(6) NULL;

ALTER TABLE team2_chainone.deliveries
    ADD COLUMN created_at datetime(6) NULL,
    ADD COLUMN updated_at datetime(6) NULL;

ALTER TABLE team2_chainone.order_payments
    ADD COLUMN received_at datetime(6) NULL,
    ADD COLUMN created_at datetime(6) NULL,
    ADD COLUMN updated_at datetime(6) NULL;

-- Keep only references inside the trade DB. Company IDs refer to the RDS DB.
ALTER TABLE team2_chainone.orders
    ADD CONSTRAINT fk_orders_parent FOREIGN KEY (parent_order_id)
        REFERENCES team2_chainone.orders (order_id);

ALTER TABLE team2_chainone.deliveries
    ADD CONSTRAINT fk_deliveries_order FOREIGN KEY (order_id)
        REFERENCES team2_chainone.orders (order_id);

ALTER TABLE team2_chainone.order_payments
    ADD CONSTRAINT fk_order_payments_order FOREIGN KEY (order_id)
        REFERENCES team2_chainone.orders (order_id);
