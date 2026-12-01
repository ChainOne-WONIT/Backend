package wonit.chainone.backend.domain.credit;

import java.math.BigDecimal;
import wonit.chainone.backend.domain.company.entity.CreditInfo;

public final class CreditInfoFixtures {
    private CreditInfoFixtures() {
    }

    /** 부채비율 = liabilities / equity */
    public static CreditInfo snapshot(long liabilities, long equity, long revenue, int years, int delinquencies) {
        return CreditInfo.builder()
                .totalLiabilities(BigDecimal.valueOf(liabilities))
                .totalEquity(BigDecimal.valueOf(equity))
                .revenue(BigDecimal.valueOf(revenue))
                .businessYears(years)
                .delinquencyCount(delinquencies)
                .hasDelinquency(false)
                .hasTaxArrears(false)
                .hasBankruptcy(false)
                .hasRehabilitation(false)
                .build();
    }

    /** 화면 시안의 기업: 부채비율 205% → 230%, 매출 4% 감소, 업력 28년, 연체 없음 */
    public static CreditInfo previousOfMockup() {
        return snapshot(205, 100, 1000, 27, 0);
    }

    public static CreditInfo currentOfMockup() {
        return snapshot(230, 100, 960, 28, 0);
    }
}
