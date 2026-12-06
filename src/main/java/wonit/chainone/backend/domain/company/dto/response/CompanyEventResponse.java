package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import wonit.chainone.backend.domain.company.entity.CompanyEvent;
import wonit.chainone.backend.domain.company.enums.CompanyEventType;

public record CompanyEventResponse(
        Long companyEventId,
        Long companyId,
        String companyName,
        CompanyEventType eventType,
        LocalDate occurredOn,
        String employeeName,
        LocalDateTime createdAt
) {
    public static CompanyEventResponse from(CompanyEvent event) {
        return new CompanyEventResponse(event.getId(), event.getCompany().getId(),
                event.getCompany().getCompanyName(), event.getEventType(),
                event.getOccurredOn(), event.getEmployee().getName(), event.getCreatedAt());
    }
}
