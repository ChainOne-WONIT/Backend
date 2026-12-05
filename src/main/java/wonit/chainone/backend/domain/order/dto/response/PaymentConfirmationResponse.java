package wonit.chainone.backend.domain.order.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;

public record PaymentConfirmationResponse(
        Long orderId, String orderStatus, ReceiptStatus receiptStatus, LocalDateTime receivedAt, RepaidLoan loan
) {
    public record RepaidLoan(Long loanId, String status, BigDecimal principalAmount) {
    }
}
