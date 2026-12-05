package wonit.chainone.backend.domain.loan.dto.response;

import java.time.LocalDate;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;

public record LoanApprovalResponse(
        Long loanId,
        LoanStatus status,
        LoanReviewStatus reviewStatus,
        LocalDate loanExecutionDate,
        LocalDate loanExpirationDate,
        String employeeName
) {
}
