package wonit.chainone.backend.domain.credit.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum CreditRiskErrorCode implements BaseErrorCode {
    CREDIT_RISK_NOT_EVALUATED(HttpStatus.NOT_FOUND, "CREDIT_RISK_NOT_EVALUATED", "아직 신용위험 평가 결과가 없습니다."),
    CREDIT_INFO_NOT_FOUND(HttpStatus.NOT_FOUND, "CREDIT_INFO_NOT_FOUND", "평가에 사용할 신용정보가 없습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
