package wonit.chainone.backend.domain.credit.dto.response;

import java.time.LocalDateTime;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;

public record LimitApplyResponse(
        Long limitApplicationId,
        LimitApplicationStatus status,
        LocalDateTime createdAt
) {
}
