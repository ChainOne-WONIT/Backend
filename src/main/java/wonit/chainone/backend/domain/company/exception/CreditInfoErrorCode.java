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
            "플래그 검색 조건은 DELINQUENCY, TAX_ARREARS, BANKRUPTCY 중 하나여야 합니다."),
    COMPANY_NOT_FOUND(HttpStatus.NOT_FOUND, "COMPANY_NOT_FOUND", "기업을 찾을 수 없습니다."),
    EMPLOYEE_NOT_FOUND(HttpStatus.NOT_FOUND, "EMPLOYEE_NOT_FOUND", "직원 정보를 찾을 수 없습니다."),
    INVALID_LOG_DATE(HttpStatus.BAD_REQUEST, "INVALID_LOG_DATE", "수정일은 yyyy-MM-dd 형식이어야 합니다."),
    INVALID_LOG_DATE_RANGE(HttpStatus.BAD_REQUEST, "INVALID_LOG_DATE_RANGE", "수정일 시작이 끝보다 늦을 수 없습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
