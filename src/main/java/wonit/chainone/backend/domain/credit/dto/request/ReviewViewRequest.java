package wonit.chainone.backend.domain.credit.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record ReviewViewRequest(
        @NotNull ReviewViewReason reasonCode,
        @Size(max = 200) String detailReason
) {
}
