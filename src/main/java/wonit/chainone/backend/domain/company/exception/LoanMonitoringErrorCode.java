package wonit.chainone.backend.domain.company.exception;

import lombok.AllArgsConstructor;
import lombok.Getter;
import org.springframework.http.HttpStatus;
import wonit.chainone.backend.global.code.BaseErrorCode;

// 여신 이벤트 신호·경보 조치 오류
@Getter
@AllArgsConstructor
public enum LoanMonitoringErrorCode implements BaseErrorCode {
    COMPANY_NOT_FOUND(HttpStatus.NOT_FOUND, "COMPANY_NOT_FOUND", "기업을 찾을 수 없습니다."),
    OCCURRED_ON_IN_FUTURE(HttpStatus.BAD_REQUEST, "OCCURRED_ON_IN_FUTURE", "발생일은 오늘 이후일 수 없습니다."),
    ALERT_NOT_FOUND(HttpStatus.NOT_FOUND, "ALERT_NOT_FOUND", "경보를 찾을 수 없습니다."),
    ALERT_ENDED(HttpStatus.CONFLICT, "ALERT_ENDED", "이미 끝난 경보입니다."),
    INVALID_ALERT_ACTION(HttpStatus.BAD_REQUEST, "INVALID_ALERT_ACTION",
            "조치 종류는 관찰 강화, 거래처 통지, 담당자 면담, 조치 완료 중 하나여야 합니다.");

    private final HttpStatus httpStatus;
    private final String code;
    private final String message;
}
