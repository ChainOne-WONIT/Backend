package wonit.chainone.backend.domain.order.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;

public record PaymentRegistrationResponse(
        Long orderId, String orderStatus, Long orderPaymentId, LocalDate paymentDate,
        BigDecimal paymentAmount, ReceiptStatus receiptStatus
) {
}
