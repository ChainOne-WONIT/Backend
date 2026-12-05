-- 여신 이벤트 신호·경보 조치에 필요한 스키마 변경 (#36)
-- ddl-auto=update는 MySQL ENUM 칼럼에 값을 추가하지 못하므로 새 버전을 띄우기 전에 한 번 실행한다.

-- 1. company_event.event_type에 체납(TAX_ARREARS), 회생 신청(REHABILITATION) 추가
ALTER TABLE company_event
    MODIFY COLUMN event_type
        ENUM ('CLOSED', 'DISHONORED', 'SUSPENDED', 'MERGED', 'CREDIT_RATING_DOWNGRADED',
              'TAX_ARREARS', 'REHABILITATION') NOT NULL;

-- 2. 등급 변화 메모(detail)와 취소 여부(cancelled) 칼럼 추가
ALTER TABLE company_event
    ADD COLUMN detail VARCHAR(255) NULL,
    ADD COLUMN cancelled BIT(1) NOT NULL DEFAULT b'0';

-- 3. log.action_type에 이벤트 등록(REGISTER_EVENT), 경보 조치(ALERT_ACTION) 추가
--    다른 브랜치에서 추가하는 값(UPDATE_CREDIT_INFO, NOTICE, READ_MESSAGE)도 함께 넣어 순서와 관계없이 실행할 수 있게 한다.
ALTER TABLE log
    MODIFY COLUMN action_type
        ENUM ('VIEW_EVALUATION', 'APPROVE', 'REJECT', 'UPDATE_CREDIT_INFO', 'NOTICE', 'READ_MESSAGE',
              'REGISTER_EVENT', 'ALERT_ACTION') NOT NULL;
