package wonit.chainone.backend.domain.order.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record OrderDetailResponse(
        Long id,
        String orderNumber,
        String item,
        String direction,
        String counterpartyName,
        BigDecimal amount,
        LocalDate dueDate,
        String status,
        String todo,
        String senderName,
        String receiverName,
        BigDecimal quantity,
        String place,
        LocalDate payDueDate,
        LocalDate deliveryDate,
        LocalDateTime deliveredAt,
        LocalDateTime receivedAt,
        LocalDateTime paidAt,
        LocalDateTime completedAt,
        List<HistoryEntry> history,
        /** 대금 입금 상태: PENDING 확인 전 · RECEIVED 입금 확인 · NOT_RECEIVED 미입금 신고 (지급 등록 전이면 null) */
        String receiptStatus
) {
    public record HistoryEntry(LocalDateTime date, String action, String actor) {
    }
}
