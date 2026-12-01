package wonit.chainone.backend.domain.order.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

@Getter
@AllArgsConstructor
public enum OrderErrorCode implements BaseErrorCode {
    ORDER_NOT_FOUND(HttpStatus.NOT_FOUND, "ORDER_NOT_FOUND", "발주를 찾을 수 없습니다."),
    ORDER_STATUS_CONFLICT(HttpStatus.CONFLICT, "ORDER_STATUS_CONFLICT", "수락 대기 상태의 발주만 수락할 수 있습니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
