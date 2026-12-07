-- log.action_type에 기업 가입 승인·반려 값을 추가한다.
-- 가입 승인·반려 처리일·처리자·반려 사유를 처리 기록(log)에 남기고, 가입 신청 목록이 이 기록을 읽는다.
-- MySQL ENUM 칼럼은 자동으로 늘어나지 않으므로 새 버전을 띄우기 전에 한 번 실행한다.
-- (20261206_add_loan_alert_action_types.sql을 먼저 적용한 상태 기준)
ALTER TABLE log
    MODIFY COLUMN action_type
        ENUM ('VIEW_EVALUATION', 'APPROVE', 'REJECT', 'UPDATE_CREDIT_INFO', 'NOTICE', 'READ_MESSAGE',
              'REGISTER_EVENT', 'ALERT_ACTION', 'HOLD_LOAN', 'SEND_GUARANTEE',
              'SIGNUP_APPROVE', 'SIGNUP_REJECT') NOT NULL;
