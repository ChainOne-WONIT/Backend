-- Reviewed follow-up to the four empty trade tables created on 2026-12-06.
-- Latest main reads and writes credit_info.base_date, which was absent from
-- team2_chainone_dev.credit_info and therefore from the copied target table.
-- Apply only after checking the target schema and coordinating the change.

ALTER TABLE team2_chainone.credit_info
    ADD COLUMN base_date date NULL;
