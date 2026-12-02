package wonit.chainone.backend.domain.credit.dto.request;

import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.util.List;

public record LimitApplyRequest(
        @NotNull @Positive Long buyerCompanyId,
        @NotNull @Positive Long accountId,
        @NotEmpty List<@NotNull @Positive Long> termIds
) {
}
