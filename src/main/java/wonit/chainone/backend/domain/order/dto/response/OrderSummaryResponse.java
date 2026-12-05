package wonit.chainone.backend.domain.order.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;

public record OrderSummaryResponse(
        Long id,
        String orderNumber,
        String item,
        String direction,
        String counterpartyName,
        BigDecimal amount,
        LocalDate dueDate,
        String status,
        String todo
) {
}
