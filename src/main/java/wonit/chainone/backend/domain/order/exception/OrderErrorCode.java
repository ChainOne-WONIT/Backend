package wonit.chainone.backend.domain.order.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum OrderErrorCode implements BaseErrorCode {
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "발주를 찾을 수 없습니다."),
    ORDER_STATUS_CONFLICT(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT", "현재 발주 상태에서는 요청을 처리할 수 없습니다."),
    DELIVERY_STATE_CONFLICT(HttpStatus.CONFLICT, "DELIVERY_STATE_CONFLICT", "납품 기록 상태를 확인해주세요."),
    PAYMENT_STATE_CONFLICT(HttpStatus.CONFLICT, "PAYMENT_STATE_CONFLICT", "지급 기록 상태를 확인해주세요."),
    LOAN_REPAYMENT_NOT_READY(HttpStatus.CONFLICT, "LOAN_REPAYMENT_NOT_READY", "대출 자동 상환 서비스 연계가 필요합니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
