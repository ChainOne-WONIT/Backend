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
        String excludeReason,
        /** NEW 신규 심사 · RE 재심사 (이미 최종 승인을 받은 업체가 다시 신청) */
        String reviewKind
) {
}
