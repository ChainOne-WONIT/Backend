package wonit.chainone.backend.domain.loan.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum CompanyLoanErrorCode implements BaseErrorCode {
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "발주를 찾을 수 없습니다."),
    ORDER_NOT_ACCEPTED(HttpStatus.CONFLICT, "ORDER_NOT_ACCEPTED", "수락된 발주만 생산자금을 신청할 수 있습니다."),
    ORDER_ALREADY_PAID(HttpStatus.CONFLICT, "ORDER_ALREADY_PAID", "대금 지급이 끝난 발주입니다."),
    LOAN_ALREADY_EXISTS(HttpStatus.CONFLICT, "LOAN_ALREADY_EXISTS", "이미 생산자금을 신청한 발주입니다."),
    CREDIT_LIMIT_NOT_FOUND(HttpStatus.CONFLICT, "CREDIT_LIMIT_NOT_FOUND", "발주처에 대한 승인 한도가 없습니다."),
    CREDIT_LIMIT_EXPIRED(HttpStatus.CONFLICT, "CREDIT_LIMIT_EXPIRED", "한도의 보증 기간이 끝났습니다."),
    CREDIT_LIMIT_INSUFFICIENT(HttpStatus.CONFLICT, "CREDIT_LIMIT_INSUFFICIENT", "한도 잔액이 부족합니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
