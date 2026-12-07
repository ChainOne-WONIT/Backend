package wonit.chainone.backend.domain.order.dto.response;

import java.time.LocalDateTime;

public record OrderRegistrationResponse(
        Long orderId,
        String orderNumber,
        String orderStatus,
        LocalDateTime createdAt
) {
}
