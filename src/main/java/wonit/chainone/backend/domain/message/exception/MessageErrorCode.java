package wonit.chainone.backend.domain.message.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum MessageErrorCode implements BaseErrorCode {
    MESSAGE_NOT_FOUND(HttpStatus.NOT_FOUND, "MESSAGE_NOT_FOUND", "알림을 찾을 수 없습니다."),
    MESSAGE_NOT_READABLE(HttpStatus.BAD_REQUEST, "MESSAGE_NOT_READABLE",
            "처리할 일이 있는 알림은 읽음 처리할 수 없습니다. 해당 건을 처리해 주세요.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
