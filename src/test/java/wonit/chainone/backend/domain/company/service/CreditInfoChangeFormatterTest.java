package wonit.chainone.backend.domain.company.service;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.math.BigDecimal;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;

class CreditInfoChangeFormatterTest {

    @Test
    void describesEveryChangedItem() {
        CreditInfo before = creditInfo(13, "5800000000", "1900000000", "1000000000", false, false, false, false);
        CreditInfo after = creditInfo(14, "6400000000", "2100000000", "1000000000", true, true, false, true);

        assertEquals("업력 13년 → 14년, 매출 58억 → 64억, 부채비율 190% → 210%, "
                        + "현재 연체 없음 → 있음, 세금 체납 없음 → 있음, 부도·회생 없음 → 있음",
                CreditInfoChangeFormatter.describe(before, after));
    }

    @Test
    void describesOnlyChangedItem() {
        CreditInfo before = creditInfo(3, "900000000", "3400000000", "1000000000", false, true, false, false);
        CreditInfo after = creditInfo(3, "900000000", "3400000000", "1000000000", false, false, false, false);

        assertEquals("세금 체납 있음 → 없음", CreditInfoChangeFormatter.describe(before, after));
    }

    @Test
    void showsDecimalRevenueAndMissingValues() {
        CreditInfo before = creditInfo(null, null, null, null, null, null, null, null);
        CreditInfo after = creditInfo(1, "2150000000", null, null, null, null, null, null);

        assertEquals("업력 - → 1년, 매출 - → 21.5억", CreditInfoChangeFormatter.describe(before, after));
    }

    @Test
    void firstRowAndNoChange() {
        CreditInfo row = creditInfo(3, "900000000", null, null, false, false, false, false);

        assertEquals("최초 입력", CreditInfoChangeFormatter.describe(null, row));
        assertEquals("변경 없음", CreditInfoChangeFormatter.describe(row, row));
        assertEquals("수정 대상 정보 없음", CreditInfoChangeFormatter.describe(row, null));
    }

    private CreditInfo creditInfo(Integer businessYears, String revenue, String totalLiabilities, String totalEquity,
                                  Boolean hasDelinquency, Boolean hasTaxArrears,
                                  Boolean hasBankruptcy, Boolean hasRehabilitation) {
        Company company = Company.builder().companyName("청운테크(주)").build();
        ReflectionTestUtils.setField(company, "id", 1L);
        return CreditInfo.builder()
                .company(company)
                .businessYears(businessYears)
                .revenue(revenue == null ? null : new BigDecimal(revenue))
                .totalLiabilities(totalLiabilities == null ? null : new BigDecimal(totalLiabilities))
                .totalEquity(totalEquity == null ? null : new BigDecimal(totalEquity))
                .hasDelinquency(hasDelinquency)
                .hasTaxArrears(hasTaxArrears)
                .hasBankruptcy(hasBankruptcy)
                .hasRehabilitation(hasRehabilitation)
                .build();
    }
}
