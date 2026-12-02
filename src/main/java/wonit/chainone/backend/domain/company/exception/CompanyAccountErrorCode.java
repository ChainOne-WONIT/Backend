package wonit.chainone.backend.domain.company.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum CompanyAccountErrorCode implements BaseErrorCode {
    COMPANY_NOT_APPROVED(HttpStatus.CONFLICT, "COMPANY_NOT_APPROVED", "가입 승인된 기업만 잠금을 해제할 수 있습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
