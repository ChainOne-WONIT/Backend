package wonit.chainone.backend.domain.loan.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum LoanErrorCode implements BaseErrorCode {
    INVALID_LOAN_STATUS(HttpStatus.BAD_REQUEST, "INVALID_LOAN_STATUS",
            "대출 상태는 REQUESTED, HOLD, EXECUTED, OVERDUE, REPAID 중에서 골라야 합니다."),
    INVALID_VIEW_REASON(HttpStatus.BAD_REQUEST, "INVALID_VIEW_REASON",
            "조회 사유는 승인 심사, 사후관리, 고객 문의 대응 중 하나여야 합니다."),
    LOAN_NOT_FOUND(HttpStatus.NOT_FOUND, "LOAN_NOT_FOUND", "대출을 찾을 수 없습니다."),
    EMPLOYEE_NOT_FOUND(HttpStatus.NOT_FOUND, "EMPLOYEE_NOT_FOUND", "직원 정보를 찾을 수 없습니다."),
    LOAN_NOT_REQUESTED(HttpStatus.CONFLICT, "LOAN_NOT_REQUESTED", "승인 대기 중인 대출만 보류할 수 있습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
