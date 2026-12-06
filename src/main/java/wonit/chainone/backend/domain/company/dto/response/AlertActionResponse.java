package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDateTime;

public record AlertActionResponse(
        Long alertId,
        String actionType,
        String employeeName,
        LocalDateTime createdAt
) {
}
