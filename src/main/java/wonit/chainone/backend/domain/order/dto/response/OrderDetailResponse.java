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
        List<HistoryEntry> history
) {
    public record HistoryEntry(LocalDateTime date, String action, String actor) {
    }
}
