package wonit.chainone.backend.domain.company.enums;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 기업 이벤트 신호.
 * immediateAlert = true: 점수와 관계없이 바로 경보 (부도·회생 신청·휴업·폐업)
 * scored = true: 경보 점수에 이벤트 가중치를 더함 (체납·신용등급 하락)
 */
@Getter
@RequiredArgsConstructor
public enum CompanyEventType {
    CLOSED("폐업", true, false),
    DISHONORED("부도", true, false),
    SUSPENDED("휴업", true, false),
    MERGED("합병", false, false),
    CREDIT_RATING_DOWNGRADED("신용등급 하락", false, true),
    TAX_ARREARS("체납", false, true),
    REHABILITATION("회생 신청", true, false);

    private final String label;
    private final boolean immediateAlert;
    private final boolean scored;
}
