package wonit.chainone.backend.domain.credit.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

// 한도 심사 판정 확정·신보 자료 전송 오류
@Getter
@AllArgsConstructor
public enum ReviewDecisionErrorCode implements BaseErrorCode {
    ALREADY_DECIDED(HttpStatus.CONFLICT, "ALREADY_DECIDED", "이미 판정했거나 신용보증기금에 보낸 신청입니다."),
    REASON_REQUIRED(HttpStatus.BAD_REQUEST, "REASON_REQUIRED", "시스템 판정과 다르게 확정하려면 사유를 입력해 주세요.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
