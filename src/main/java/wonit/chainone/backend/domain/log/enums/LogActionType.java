package wonit.chainone.backend.domain.log.enums;

public enum LogActionType {
    VIEW_EVALUATION, APPROVE, REJECT, NOTICE, READ_MESSAGE, UPDATE_CREDIT_INFO,
    // 이벤트 신호 등록 (target_id = company_event.id)
    REGISTER_EVENT,
    // 경보 조치 기록 (target_id = alert.id, reason = 조치 종류)
    ALERT_ACTION,
    // 대출 보류 (target_id = loan.id, reason = 보류 사유)
    HOLD_LOAN,
    // 신용보증기금에 한도 신청 자료 보냄 (target_id = limit_application.id)
    SEND_GUARANTEE,
    // 기업 가입 승인·반려 (target_id = company.id, reason = 반려 사유)
    SIGNUP_APPROVE, SIGNUP_REJECT
}
