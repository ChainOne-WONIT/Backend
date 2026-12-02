-- LOCAL TEST DATABASE ONLY: demo accounts use the public password Chainone123!.
-- Existing rows are never overwritten. Apply the schema migration first.
-- Execute the whole file in the intended local application schema.

INSERT INTO employee (employee_no, password, name, role, created_at, updated_at)
SELECT 'ops_admin_33', '$2a$10$ywrauqNMDHrV5PHuZTVoyeQKuC/k3y.KwZW.6Xeto7RWQeuisMFx.', '운영 테스트 관리자', 'ADMIN', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM employee WHERE employee_no = 'ops_admin_33');

INSERT INTO employee (employee_no, password, name, role, created_at, updated_at)
SELECT 'ops_reviewer_33', '$2a$10$ywrauqNMDHrV5PHuZTVoyeQKuC/k3y.KwZW.6Xeto7RWQeuisMFx.', '심사 테스트 직원', 'REVIEWER', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM employee WHERE employee_no = 'ops_reviewer_33');

INSERT INTO company (business_number, login_id, password, company_name, ceo_name, industry,
    status, login_fail_count, locked, postal_code, address, address_detail,
    contact_name, contact_department_position, contact_phone, contact_email, created_at, updated_at)
SELECT '9300000033', 'ops_signup_33', '$2a$10$ywrauqNMDHrV5PHuZTVoyeQKuC/k3y.KwZW.6Xeto7RWQeuisMFx.', '운영테스트 대기기업', '테스트 대표', '금속 가공',
    'PENDING', 0, false, '15588', '경기도 안산시', '테스트 2동',
    '테스트 담당자', '운영 / 담당', '010-0000-0033', 'ops33@example.com', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM company WHERE login_id = 'ops_signup_33' OR business_number = '9300000033');

INSERT INTO company (business_number, login_id, password, company_name, ceo_name, industry,
    status, login_fail_count, locked, postal_code, address, address_detail,
    contact_name, contact_department_position, contact_phone, contact_email, created_at, updated_at)
SELECT '9300000034', 'ops_approved_33', '$2a$10$ywrauqNMDHrV5PHuZTVoyeQKuC/k3y.KwZW.6Xeto7RWQeuisMFx.', '운영테스트 승인기업', '테스트 대표', '금속 가공',
    'APPROVED', 0, false, '15588', '경기도 안산시', '테스트 2동',
    '테스트 담당자', '운영 / 담당', '010-0000-0033', 'ops33@example.com', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM company WHERE login_id = 'ops_approved_33' OR business_number = '9300000034');

INSERT INTO company (business_number, login_id, password, company_name, ceo_name, industry,
    status, login_fail_count, locked, postal_code, address, address_detail,
    contact_name, contact_department_position, contact_phone, contact_email, created_at, updated_at)
SELECT '9300000035', 'ops_rejected_33', '$2a$10$ywrauqNMDHrV5PHuZTVoyeQKuC/k3y.KwZW.6Xeto7RWQeuisMFx.', '운영테스트 반려기업', '테스트 대표', '금속 가공',
    'REJECTED', 0, false, '15588', '경기도 안산시', '테스트 2동',
    '테스트 담당자', '운영 / 담당', '010-0000-0033', 'ops33@example.com', CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM company WHERE login_id = 'ops_rejected_33' OR business_number = '9300000035');

INSERT INTO term (term_type, version, term_title, is_active, is_required, created_at, updated_at)
SELECT 'SERVICE', 'ops-test-33', '서비스 이용약관', true, true, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM term WHERE term_type = 'SERVICE' AND is_active = true);

INSERT INTO term (term_type, version, term_title, is_active, is_required, created_at, updated_at)
SELECT 'FINANCIAL_INFO', 'ops-test-33', '금융거래정보 제공 동의 (리스크 경보 목적)', true, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM term WHERE term_type = 'FINANCIAL_INFO' AND is_active = true);

INSERT INTO term (term_type, version, term_title, is_active, is_required, created_at, updated_at)
SELECT 'CREDIT_INFO', 'ops-test-33', '신용정보 제공 동의 (리스크 경보 목적)', true, false, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
WHERE NOT EXISTS (SELECT 1 FROM term WHERE term_type = 'CREDIT_INFO' AND is_active = true);

INSERT INTO company_term (company_id, term_id, is_agreed, created_at, updated_at)
SELECT c.id, t.id,
    CASE WHEN t.is_required = false AND
        (t.term_type = 'CREDIT_INFO' OR t.term_title LIKE '신용정보 제공 동의%') THEN false ELSE true END,
    CURRENT_TIMESTAMP, CURRENT_TIMESTAMP
FROM company c CROSS JOIN term t
WHERE c.login_id = 'ops_signup_33' AND t.is_active = true
  AND NOT EXISTS (SELECT 1 FROM company_term ct WHERE ct.company_id = c.id AND ct.term_id = t.id);
