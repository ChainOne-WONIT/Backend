package wonit.chainone.backend.domain.term.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum TermErrorCode implements BaseErrorCode {
    TERM_NOT_FOUND(HttpStatus.NOT_FOUND, "TERM_NOT_FOUND", "존재하지 않거나 사용 중이 아닌 약관입니다."),
    REQUIRED_TERM_NOT_CHANGEABLE(HttpStatus.BAD_REQUEST, "COMMON4000", "필수 약관은 철회할 수 없습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
