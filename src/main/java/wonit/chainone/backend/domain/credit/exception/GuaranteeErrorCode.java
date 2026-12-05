package wonit.chainone.backend.domain.credit.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum GuaranteeErrorCode implements BaseErrorCode {
    LIMIT_APPLICATION_NOT_FOUND(HttpStatus.NOT_FOUND, "LIMIT_APPLICATION_4041", "한도 신청을 찾을 수 없습니다."),
    NOT_PENDING_GUARANTEE(HttpStatus.CONFLICT, "LIMIT_APPLICATION_4091", "신보 심사 중인 한도 신청이 아닙니다."),
    GUARANTEE_SUPPLY_EXCEEDED(HttpStatus.CONFLICT, "LIMIT_APPLICATION_4092", "보증 공급 총액을 넘어 승인할 수 없습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
