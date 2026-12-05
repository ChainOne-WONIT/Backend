package wonit.chainone.backend.domain.message.dto.response;

import java.time.LocalDateTime;

public record EmployeeMessageResponse(
        String messageId,
        LocalDateTime createdAt,
        String tag,
        boolean urgent,
        String title,
        String detail,
        String to,
        boolean readOnOpen
) {
}
