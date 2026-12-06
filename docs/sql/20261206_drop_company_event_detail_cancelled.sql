-- company_event를 ERD 기준(company_event_id, event_type, company_id, employee_id, occurred_on, created_at)으로 되돌린다.
-- #37에서 추가했던 detail, cancelled 칼럼은 ERD에 없으므로 삭제한다.
-- 20261202 스크립트의 이전 버전(칼럼 추가 포함)을 이미 실행한 DB에서만 실행한다.
ALTER TABLE company_event
    DROP COLUMN detail,
    DROP COLUMN cancelled;
