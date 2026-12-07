-- 기업 한도 신청은 신용정보가 아직 없는 신규 기업도 받는다.
-- ERD의 limit_application에는 credit_info 칸이 없고, 신용정보는 은행 심사에서 채운다.
ALTER TABLE limit_application MODIFY credit_info_id BIGINT NULL;
