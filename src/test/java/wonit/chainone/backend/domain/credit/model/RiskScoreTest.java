package wonit.chainone.backend.domain.credit.model;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;

class RiskScoreTest {

    @Test
    void mapsPolicyThresholds() {
        assertEquals(0, RiskScore.of(BigDecimal.ZERO));
        assertEquals(15, RiskScore.of(new BigDecimal("0.012")));
        assertEquals(50, RiskScore.of(new BigDecimal("0.04")));
        assertEquals(75, RiskScore.of(new BigDecimal("0.08")));
        assertEquals(100, RiskScore.of(new BigDecimal("0.5")));
    }
}
