package wonit.chainone.backend.domain.company.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import java.time.LocalDate;
import wonit.chainone.backend.domain.company.enums.CompanyEventType;

public record CompanyEventRequest(
        @NotNull @Positive Long companyId,
        @NotNull CompanyEventType eventType,
        @NotNull LocalDate occurredOn
) {
}
