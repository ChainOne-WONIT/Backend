package wonit.chainone.backend.domain.loan.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;

public record LoanApplyResponse(
        Long loanId,
        Long orderId,
        BigDecimal loanAmount,
        LoanStatus status,
        LocalDateTime createdAt
) {
}
