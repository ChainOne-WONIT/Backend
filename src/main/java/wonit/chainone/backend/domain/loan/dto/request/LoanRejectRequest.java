package wonit.chainone.backend.domain.loan.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record LoanRejectRequest(
        @NotBlank @Size(max = 255) String reviewReason
) {
}
