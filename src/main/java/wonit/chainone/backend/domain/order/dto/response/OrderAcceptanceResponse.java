package wonit.chainone.backend.domain.order.dto.response;

import java.time.LocalDateTime;

public record OrderAcceptanceResponse(Long orderId, String orderStatus, LocalDateTime acceptedAt) {
}
