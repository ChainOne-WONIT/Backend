-- log.action_type에 대출 보류·신보 자료 전송 값을 추가한다.
-- ddl-auto=update는 MySQL ENUM 칼럼에 값을 추가하지 못하므로 새 버전을 띄우기 전에 한 번 실행한다.
ALTER TABLE log
    MODIFY COLUMN action_type
        ENUM ('VIEW_EVALUATION', 'APPROVE', 'REJECT', 'UPDATE_CREDIT_INFO', 'NOTICE', 'READ_MESSAGE',
              'REGISTER_EVENT', 'ALERT_ACTION', 'HOLD_LOAN', 'SEND_GUARANTEE') NOT NULL;
