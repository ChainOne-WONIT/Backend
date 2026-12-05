package wonit.chainone.backend.domain.credit.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum ReviewErrorCode implements BaseErrorCode {
    INVALID_DATE_RANGE(HttpStatus.BAD_REQUEST, "INVALID_DATE_RANGE", "신청기간이 올바르지 않습니다."),
    APPLICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "APPLICATION_NOT_FOUND", "한도 신청을 찾을 수 없습니다."),
    EMPLOYEE_ACCESS_DENIED(HttpStatus.FORBIDDEN, "EMPLOYEE_ACCESS_DENIED", "행원 계정으로 접근해야 합니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
