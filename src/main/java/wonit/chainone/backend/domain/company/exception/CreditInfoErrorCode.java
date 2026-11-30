package wonit.chainone.backend.domain.company.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum CreditInfoErrorCode implements BaseErrorCode {
    INVALID_GRADE_STATUS(HttpStatus.BAD_REQUEST, "INVALID_GRADE_STATUS",
            "등급 검색 조건은 STABLE, WATCH, EXCLUDED 중 하나여야 합니다."),
    INVALID_CREDIT_INFO_FLAG(HttpStatus.BAD_REQUEST, "INVALID_CREDIT_INFO_FLAG",
            "플래그 검색 조건은 DELINQUENCY, TAX_ARREARS, CLOSED, BANKRUPTCY 중 하나여야 합니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
