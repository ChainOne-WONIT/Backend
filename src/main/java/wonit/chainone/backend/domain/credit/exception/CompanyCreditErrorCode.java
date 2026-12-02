package wonit.chainone.backend.domain.credit.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum CompanyCreditErrorCode implements BaseErrorCode {
    INVALID_TERM(HttpStatus.BAD_REQUEST, "INVALID_TERM", "한도 신청 약관이 아닌 약관이 포함되어 있습니다."),
    REQUIRED_TERM_NOT_AGREED(HttpStatus.BAD_REQUEST, "REQUIRED_TERM_NOT_AGREED", "필수 약정에 동의해야 합니다."),
    NO_ACCEPTED_ORDER(HttpStatus.CONFLICT, "NO_ACCEPTED_ORDER", "수락된 발주가 있는 거래 상대에게만 한도를 신청할 수 있습니다."),
    LIMIT_APPLICATION_IN_PROGRESS(HttpStatus.CONFLICT, "LIMIT_APPLICATION_IN_PROGRESS", "이미 심사 중인 한도 신청이 있습니다."),
    LIMIT_ALREADY_APPROVED(HttpStatus.CONFLICT, "LIMIT_ALREADY_APPROVED", "이미 승인된 한도가 있습니다."),
    CREDIT_INFO_NOT_FOUND(HttpStatus.CONFLICT, "CREDIT_INFO_NOT_FOUND", "기업 신용 정보가 없어 한도를 신청할 수 없습니다."),
    CREDIT_RISK_NOT_EVALUATED(HttpStatus.NOT_FOUND, "CREDIT_RISK_NOT_EVALUATED", "아직 신용위험 평가 결과가 없습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
