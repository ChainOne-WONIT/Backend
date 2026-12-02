package wonit.chainone.backend.domain.credit.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

/**
 * 거래 상대(발주처) 하나의 내 한도.
 * status: limit_application.status 값, 신청 전(수락된 발주만 있음)이면 NONE
 */
public record CompanyLimitResponse(
        Long buyerCompanyId,
        String buyerCompanyName,
        Long limitApplicationId,
        String status,
        LocalDateTime createdAt,
        BigDecimal approvedAmount,
        BigDecimal usedAmount,
        LocalDate endDate
) {
    public static final String NONE = "NONE";
}
