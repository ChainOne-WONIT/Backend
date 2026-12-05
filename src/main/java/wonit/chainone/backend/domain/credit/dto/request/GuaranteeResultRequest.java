package wonit.chainone.backend.domain.credit.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.LocalDate;

public record GuaranteeResultRequest(
        @NotNull Boolean approved,
        BigDecimal approvedAmount,
        LocalDate startDate,
        LocalDate endDate,
        @Size(max = 255) String reason
) {
}
