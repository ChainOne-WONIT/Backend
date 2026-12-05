package wonit.chainone.backend.domain.order.dto.response;

import java.time.LocalDateTime;

public record ReceiptConfirmationResponse(
        Long orderId, String orderStatus, LocalDateTime receiptConfirmedAt, boolean isAutoConfirmed
) {
}
