package wonit.chainone.backend.domain.loan.dto.response;

import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;

public record LoanRejectResponse(
        Long loanId,
        LoanReviewStatus reviewStatus,
        String reviewReason
) {
}
