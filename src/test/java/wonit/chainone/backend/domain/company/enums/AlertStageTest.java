package wonit.chainone.backend.domain.company.enums;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;

class AlertStageTest {
    @Test
    void stageFollowsSpecThresholds() {
        assertEquals(AlertStage.STABLE, AlertStage.of((BigDecimal) null));
        assertEquals(AlertStage.STABLE, AlertStage.of(new BigDecimal("39.99")));
        assertEquals(AlertStage.CAUTION, AlertStage.of(new BigDecimal("40")));
        assertEquals(AlertStage.CAUTION, AlertStage.of(69));
        assertEquals(AlertStage.DANGER, AlertStage.of(70));
        assertEquals("위험", AlertStage.DANGER.getLabel());
    }

    @Test
    void alertStartsAtCautionThreshold() {
        assertFalse(AlertStage.isAlert(new BigDecimal("39")));
        assertTrue(AlertStage.isAlert(new BigDecimal("40")));
    }

    @Test
    void gradeFollowsSameThresholds() {
        assertNull(AlertStage.gradeOf(null));
        assertEquals(GradeStatus.STABLE, AlertStage.gradeOf(39));
        assertEquals(GradeStatus.WATCH, AlertStage.gradeOf(40));
        assertEquals(GradeStatus.EXCLUDED, AlertStage.gradeOf(70));
    }
}
