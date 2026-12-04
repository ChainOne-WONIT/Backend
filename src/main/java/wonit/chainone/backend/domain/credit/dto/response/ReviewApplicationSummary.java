package wonit.chainone.backend.domain.credit.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;

public record ReviewApplicationSummary(
        Long limitApplicationId,
        String supplierCompanyName,
        String buyerCompanyName,
        LocalDateTime createdAt,
        BigDecimal defaultProbability,
        GradeStatus gradeStatus,
        LimitApplicationStatus status,
        BigDecimal approvedAmount,
        LocalDate endDate,
        String excludeReason
) {
}
