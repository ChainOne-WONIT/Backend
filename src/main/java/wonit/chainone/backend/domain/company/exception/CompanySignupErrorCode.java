package wonit.chainone.backend.domain.company.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum CompanySignupErrorCode implements BaseErrorCode {
    LOGIN_ID_ALREADY_USED(HttpStatus.CONFLICT, "LOGIN_ID_ALREADY_USED", "이미 사용 중인 아이디입니다."),
    BUSINESS_NUMBER_ALREADY_USED(HttpStatus.CONFLICT, "BUSINESS_NUMBER_ALREADY_USED", "이미 등록된 사업자번호입니다."),
    PAYOUT_ACCOUNT_ALREADY_USED(HttpStatus.CONFLICT, "PAYOUT_ACCOUNT_ALREADY_USED", "이미 다른 기업이 등록한 계좌입니다."),
    PASSWORD_MISMATCH(HttpStatus.BAD_REQUEST, "PASSWORD_MISMATCH", "비밀번호 확인이 일치하지 않습니다."),
    SIGNUP_CONFLICT(HttpStatus.CONFLICT, "SIGNUP_CONFLICT", "가입 정보를 저장하지 못했습니다. 입력값을 확인해 주세요."),
    SIGNUP_STATUS_CONFLICT(HttpStatus.CONFLICT, "SIGNUP_STATUS_CONFLICT", "이미 승인하거나 반려한 가입 신청입니다."),
    INVALID_TERM(HttpStatus.BAD_REQUEST, "INVALID_TERM", "활성화되지 않았거나 존재하지 않는 약관입니다."),
    DUPLICATE_TERM(HttpStatus.BAD_REQUEST, "DUPLICATE_TERM", "동일한 약관이 중복 제출되었습니다."),
    REQUIRED_TERM_NOT_AGREED(HttpStatus.BAD_REQUEST, "REQUIRED_TERM_NOT_AGREED", "필수 약관에 동의해야 합니다."),
    TERMS_UNAVAILABLE(HttpStatus.SERVICE_UNAVAILABLE, "TERMS_UNAVAILABLE", "현재 가입 가능한 약관이 없습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
