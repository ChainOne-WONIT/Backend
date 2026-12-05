package wonit.chainone.backend.domain.log.dto.response;

import java.time.LocalDateTime;
import wonit.chainone.backend.domain.log.enums.LogActionType;

public record EmployeeLogResponse(
        Long logId,
        LocalDateTime createdAt,
        LogActionType actionType,
        String content
) {
}
