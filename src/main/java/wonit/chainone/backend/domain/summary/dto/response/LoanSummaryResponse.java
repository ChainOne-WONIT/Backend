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
            long cautionCompanies
    ) {
    }

    public record Product(
            BigDecimal guaranteeTotal,
            BigDecimal approvedLimitSum,
            BigDecimal loanBalanceSum
    ) {
    }
}
