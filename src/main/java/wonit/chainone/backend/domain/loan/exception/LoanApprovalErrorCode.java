package wonit.chainone.backend.domain.loan.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum LoanApprovalErrorCode implements BaseErrorCode {
    LOAN_NOT_FOUND(HttpStatus.NOT_FOUND, "LOAN_NOT_FOUND", "대출을 찾을 수 없습니다."),
    LOAN_NOT_PENDING(HttpStatus.CONFLICT, "LOAN_NOT_PENDING", "승인 대기나 보류 중인 대출만 승인할 수 있습니다."),
    CREDIT_LIMIT_INSUFFICIENT(HttpStatus.CONFLICT, "CREDIT_LIMIT_INSUFFICIENT", "한도 잔액이 부족합니다."),
    CREDIT_LIMIT_EXPIRED(HttpStatus.CONFLICT, "CREDIT_LIMIT_EXPIRED", "한도의 보증 기간이 아닙니다."),
    DELIVERY_DUE_DATE_MISSING(HttpStatus.CONFLICT, "DELIVERY_DUE_DATE_MISSING",
            "근거 발주에 납기일이 없어 만기일을 정할 수 없습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
