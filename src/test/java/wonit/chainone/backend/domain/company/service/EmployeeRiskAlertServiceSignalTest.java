package wonit.chainone.backend.domain.company.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import wonit.chainone.backend.domain.company.dto.response.RiskAlertResponses.Signal;

class EmployeeRiskAlertServiceSignalTest {

    @Test
    void aiScoreLineIsItsOwnSignalWithParsedScore() {
        Signal signal = EmployeeRiskAlertService.signal("AI 위험 평가 73점");

        assertEquals("aiScore", signal.kind());
        assertEquals("AI 위험 평가", signal.label());
        assertEquals("AI 위험 평가 73점", signal.detail());
        assertEquals(73, signal.points());
    }

    @Test
    void eventAndDelayLinesKeepTheirKinds() {
        Signal event = EmployeeRiskAlertService.signal("이벤트: 체납 (2026-11-30)");
        assertEquals("event", event.kind());
        assertEquals(30, event.points());

        Signal repay = EmployeeRiskAlertService.signal("상환 지연 12일 (+20)");
        assertEquals("repayDelay", repay.kind());
        assertEquals("상환 지연 12일", repay.detail());
        assertEquals(20, repay.points());
    }
}
