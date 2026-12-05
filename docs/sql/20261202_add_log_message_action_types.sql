-- log.action_type에 공지(NOTICE)와 알림 읽음(READ_MESSAGE) 값을 추가한다. (#27)
-- ddl-auto=update는 MySQL ENUM 칼럼에 값을 추가하지 못하므로 새 버전을 띄우기 전에 한 번 실행한다.
-- UPDATE_CREDIT_INFO는 #18(기업 심사 정보 수정 이력)에서 추가하는 값으로, 미리 넣어도 기존 데이터에 영향이 없다.
ALTER TABLE log
    MODIFY COLUMN action_type
        ENUM ('VIEW_EVALUATION', 'APPROVE', 'REJECT', 'UPDATE_CREDIT_INFO', 'NOTICE', 'READ_MESSAGE') NOT NULL;

-- 공지 등록 예시 (공지 등록 API가 생기기 전까지 SQL로 넣는다)
-- reason의 첫 줄이 제목, 나머지 줄이 본문 문단이다. employee_id는 작성 직원, company_id는 관련 기업(없으면 NULL)이다.
-- INSERT INTO log (action_type, outcome, reason, employee_id, company_id, created_at, updated_at)
-- VALUES ('NOTICE', 'SUCCESS',
--         CONCAT('경보 단계 기준 변경 (주의 45점 → 50점)', '\n', '11월 20일부터 주의 단계 기준을 50점 이상으로 바꿉니다.'),
--         1, NULL, NOW(), NOW());
