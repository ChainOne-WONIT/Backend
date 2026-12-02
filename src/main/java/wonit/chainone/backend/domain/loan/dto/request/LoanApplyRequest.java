package wonit.chainone.backend.domain.loan.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;

public record LoanApplyRequest(
        @NotNull @Positive Long orderId
) {
}
