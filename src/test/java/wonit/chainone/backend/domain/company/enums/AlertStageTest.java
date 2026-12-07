package wonit.chainone.backend.domain.company.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class AlertStageTest {
    @Test
    void stageFollowsSpecThresholds() {
        assertEquals(AlertStage.NORMAL, AlertStage.of(null));
        assertEquals(AlertStage.NORMAL, AlertStage.of(new BigDecimal("39.99")));
        assertEquals(AlertStage.WATCH, AlertStage.of(new BigDecimal("40")));
        assertEquals(AlertStage.CAUTION, AlertStage.of(new BigDecimal("50.00")));
        assertEquals(AlertStage.ALERT, AlertStage.of(new BigDecimal("60")));
        assertEquals("주의", AlertStage.CAUTION.getLabel());
    }

    @Test
    void codeIsStageNumberSavedToAlertCode() {
        assertEquals(0, AlertStage.NORMAL.getCode());
        assertEquals(1, AlertStage.WATCH.getCode());
        assertEquals(2, AlertStage.CAUTION.getCode());
        assertEquals(3, AlertStage.ALERT.getCode());
    }
}
