package wonit.chainone.backend.domain.order.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;

public record PaymentDelayResponse(
        Long orderPaymentId,
        Long orderId,
        String orderNumber,
        String itemName,
        Long buyerCompanyId,
        String buyerCompanyName,
        Long supplierCompanyId,
        String supplierCompanyName,
        BigDecimal paymentAmount,
        LocalDate expectedPaymentDate,
        Long delayDays,
        ReceiptStatus receiptStatus
) {
}
