package wonit.chainone.backend.domain.order.dto.response;

import wonit.chainone.backend.domain.order.enums.ReceiptStatus;

public record PaymentNotReceivedResponse(Long orderId, String orderStatus, ReceiptStatus receiptStatus) {
}
