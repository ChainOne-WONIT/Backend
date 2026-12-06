package wonit.chainone.backend.domain.loan.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum LoanRejectErrorCode implements BaseErrorCode {
    LOAN_NOT_FOUND(HttpStatus.NOT_FOUND, "LOAN_NOT_FOUND", "대출을 찾을 수 없습니다."),
    LOAN_NOT_UNDER_REVIEW(HttpStatus.CONFLICT, "LOAN_NOT_UNDER_REVIEW", "심사 대기 중인 대출만 거절할 수 있습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
