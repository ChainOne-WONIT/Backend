package wonit.chainone.backend.domain.order.dto.response;

import java.time.LocalDate;

public record DeliveryRegistrationResponse(
        Long orderId, String orderStatus, Long deliveryId, LocalDate deliveryDate,
        boolean isDelayed, LocalDate paymentDeadline
) {
}
