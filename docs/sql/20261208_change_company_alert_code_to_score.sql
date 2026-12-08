-- company.alert_code에 경보 단계 번호(0~3) 대신 AI 위험평가 점수(0~100)를 저장한다.
-- 기존 값은 단계 번호라 점수로 읽으면 안 되므로 비운다. 다음 배치가 점수를 다시 채운다.
UPDATE company
SET alert_code = NULL;

ALTER TABLE company
    MODIFY COLUMN alert_code INT NULL;
