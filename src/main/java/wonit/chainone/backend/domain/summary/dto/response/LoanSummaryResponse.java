package wonit.chainone.backend.domain.summary.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

// 여신 대시보드(L0100) 업무 현황·상품 한도 현황
public record LoanSummaryResponse(
        LocalDate asOf,
        Counts counts,
        Product product
) {
    public record Counts(
            long signupPending,
            long reviewPending,
            long loanPending,
            long alertCompanies,
            /** 위험 단계(70점 이상) 경보가 있는 기업 수 */
            long dangerCompanies
    ) {
    }

    public record Product(
            BigDecimal guaranteeTotal,
            BigDecimal approvedLimitSum,
            BigDecimal loanBalanceSum
    ) {
    }
}
