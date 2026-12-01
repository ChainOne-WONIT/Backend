package wonit.chainone.backend.domain.credit.model;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static wonit.chainone.backend.domain.credit.CreditInfoFixtures.currentOfMockup;
import static wonit.chainone.backend.domain.credit.CreditInfoFixtures.previousOfMockup;
import static wonit.chainone.backend.domain.credit.CreditInfoFixtures.snapshot;

import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.credit.enums.RiskFactorType;

class CreditRiskFactorExtractorTest {
    private final CreditRiskFactorExtractor extractor = new CreditRiskFactorExtractor();

    @Test
    void mockupCompanyProducesScreenFactors() {
        List<RiskFactor> factors = extractor.extract(currentOfMockup(), previousOfMockup());

        assertEquals(List.of(
                new RiskFactor("DEBT_RATIO_INCREASED", RiskFactorType.NEGATIVE, "부채비율이 상승했습니다. (205% → 230%)"),
                new RiskFactor("REVENUE_DECREASED", RiskFactorType.NEGATIVE,
                        "최근 매출액이 직전 신용정보 대비 4% 감소했습니다."),
                new RiskFactor("LONG_HISTORY_NO_DELINQUENCY", RiskFactorType.POSITIVE,
                        "업력 28년, 연체 없이 거래를 이어 오고 있습니다.")
        ), factors);
    }

    @Test
    void withoutPreviousSnapshotOnlyAbsoluteFactorsAppear() {
        List<RiskFactor> factors = extractor.extract(snapshot(250, 100, 1000, 2, 0), null);

        assertEquals(List.of("HIGH_DEBT_RATIO", "SHORT_HISTORY"),
                factors.stream().map(RiskFactor::code).toList());
    }

    @Test
    void negativesComeFirstAndListIsCapped() {
        CreditInfo current = snapshot(300, 100, 800, 1, 2);
        ReflectionTestUtils.setField(current, "hasTaxArrears", true);

        List<RiskFactor> factors = extractor.extract(current, snapshot(200, 100, 1000, 0, 0));

        assertEquals(CreditRiskFactorExtractor.MAX_FACTORS, factors.size());
        assertTrue(factors.stream().allMatch(factor -> factor.type() == RiskFactorType.NEGATIVE));
    }
}
