package wonit.chainone.backend.domain.loan.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

// 기업 한도 신청·생산자금 신청·내 정보 오류
@Getter
@AllArgsConstructor
public enum CompanyFundErrorCode implements BaseErrorCode {
    COMPANY_NOT_FOUND(HttpStatus.NOT_FOUND, "COMPANY_NOT_FOUND", "기업을 찾을 수 없습니다."),
    LIMIT_ALREADY_APPLIED(HttpStatus.CONFLICT, "LIMIT_ALREADY_APPLIED", "이미 기업 한도를 신청했습니다."),
    LIMIT_NOT_APPROVED(HttpStatus.CONFLICT, "LIMIT_NOT_APPROVED", "심사가 끝난 뒤에 재신청할 수 있습니다."),
    NO_RECEIVED_ORDERS(HttpStatus.BAD_REQUEST, "NO_RECEIVED_ORDERS",
            "한도 심사에 쓸 받은 발주가 없습니다. 발주를 받은 뒤 신청해 주세요."),
    ACCOUNT_MISSING(HttpStatus.BAD_REQUEST, "ACCOUNT_MISSING", "대금 수령 계좌가 등록되어 있지 않습니다."),
    CREDIT_INFO_MISSING(HttpStatus.BAD_REQUEST, "CREDIT_INFO_MISSING", "심사에 쓸 기업 신용정보가 아직 없습니다."),
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "발주를 찾을 수 없습니다."),
    LOAN_NOT_ELIGIBLE(HttpStatus.CONFLICT, "LOAN_NOT_ELIGIBLE", "지금은 생산자금을 신청할 수 없습니다."),
    INVALID_LOAN_AMOUNT(HttpStatus.BAD_REQUEST, "INVALID_LOAN_AMOUNT", "신청 금액은 신청 가능 금액 안에서 입력해 주세요."),
    LOAN_NOT_FOUND(HttpStatus.NOT_FOUND, "LOAN_NOT_FOUND", "대출을 찾을 수 없습니다."),
    LOAN_NOT_INCREASABLE(HttpStatus.CONFLICT, "LOAN_NOT_INCREASABLE", "지금은 추가 실행할 수 없습니다."),
    TERM_NOT_FOUND(HttpStatus.NOT_FOUND, "TERM_NOT_FOUND", "약관을 찾을 수 없습니다."),
    REQUIRED_TERM(HttpStatus.BAD_REQUEST, "REQUIRED_TERM", "필수 항목은 바꿀 수 없습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
