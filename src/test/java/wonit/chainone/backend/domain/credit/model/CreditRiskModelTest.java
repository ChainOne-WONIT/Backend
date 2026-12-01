package wonit.chainone.backend.domain.credit.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static wonit.chainone.backend.domain.credit.CreditInfoFixtures.currentOfMockup;
import static wonit.chainone.backend.domain.credit.CreditInfoFixtures.previousOfMockup;
import static wonit.chainone.backend.domain.credit.CreditInfoFixtures.snapshot;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;

class CreditRiskModelTest {
    private final CreditRiskModel model = new CreditRiskModel();

    @Test
    void healthyLongStandingCompanyIsStable() {
        CreditRiskAssessment result = model.assess(currentOfMockup(), previousOfMockup());

        assertEquals(GradeStatus.STABLE, result.gradeStatus());
        double probability = result.defaultProbability().doubleValue();
        assertTrue(probability > 0.01 && probability < 0.02, "probability=" + probability);
    }

    @Test
    void sameInputGivesSameResult() {
        assertEquals(model.assess(currentOfMockup(), previousOfMockup()),
                model.assess(currentOfMockup(), previousOfMockup()));
    }

    @Test
    void delinquentYoungCompanyWithTaxArrearsIsExcluded() {
        CreditInfo info = snapshot(400, 100, 500, 1, 3);
        ReflectionTestUtils.setField(info, "hasTaxArrears", true);

        assertEquals(GradeStatus.EXCLUDED, model.assess(info, null).gradeStatus());
    }

    @Test
    void bankruptcyHistoryIsExcludedRegardlessOfProbability() {
        CreditInfo info = currentOfMockup();
        ReflectionTestUtils.setField(info, "hasBankruptcy", true);

        CreditRiskAssessment result = model.assess(info, previousOfMockup());

        assertTrue(result.defaultProbability().doubleValue() < CreditRiskModel.STABLE_LIMIT);
        assertEquals(GradeStatus.EXCLUDED, result.gradeStatus());
    }

    @Test
    void missingFinancialsDoNotFail() {
        assertEquals(GradeStatus.STABLE, model.assess(CreditInfo.builder().build(), null).gradeStatus());
    }

    @Test
    void scoreMapsPolicyThresholds() {
        assertEquals(0, CreditRiskModel.toScore(BigDecimal.ZERO));
        assertEquals(50, CreditRiskModel.toScore(new BigDecimal("0.04")));
        assertEquals(75, CreditRiskModel.toScore(new BigDecimal("0.08")));
        assertEquals(100, CreditRiskModel.toScore(new BigDecimal("0.5")));
    }
}
