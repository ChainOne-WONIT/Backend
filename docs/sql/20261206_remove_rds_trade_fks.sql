-- DRAFT ONLY. Review the backup, maintenance window, and deployment order first.
-- Verified on 2026-12-06: credit_info, orders, deliveries, order_payments,
-- limit_application, loan, and loan_repayment each contained zero rows in
-- chainone_service. The old RDS trade tables are intentionally left in place.
-- MySQL DDL commits implicitly; do not assume these statements roll back together.

-- The referenced records will live in team2_chainone, so MySQL cannot enforce
-- these relationships inside chainone_service after the application switches.
ALTER TABLE chainone_service.limit_application
    DROP FOREIGN KEY FKjbfsmwg0ndmsuqntgc8ror4g;

ALTER TABLE chainone_service.limit_application
    DROP FOREIGN KEY fk_limit_application_basis_order;

ALTER TABLE chainone_service.loan
    DROP FOREIGN KEY FKikyu48ynbtvnw5ihyetkhqca5;

ALTER TABLE chainone_service.loan_repayment
    DROP FOREIGN KEY FKqturkrdvv054y0itbnqige8q9;
