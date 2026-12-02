package wonit.chainone.backend.domain.summary.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

// 운영 대시보드(O0100) 업무 현황·상품 한도 현황
public record OperationSummaryResponse(
        LocalDate asOf,
        Counts counts,
        Product product
) {
    public record Counts(
            long signupPending,
            long reviewPending,
            long loanPending,
            long alertCompanies
    ) {
    }

    public record Product(
            BigDecimal guaranteeTotal,
            BigDecimal approvedLimitSum,
            BigDecimal loanBalanceSum,
            BigDecimal remainingGuarantee
    ) {
    }
}
