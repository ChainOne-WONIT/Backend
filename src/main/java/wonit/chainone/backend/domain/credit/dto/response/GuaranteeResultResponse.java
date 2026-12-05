package wonit.chainone.backend.domain.credit.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;

public record GuaranteeResultResponse(
        Long limitApplicationId,
        LimitApplicationStatus status,
        Long creditLimitId,
        BigDecimal approvedAmount,
        LocalDate startDate,
        LocalDate endDate
) {
    public static GuaranteeResultResponse approved(Long applicationId, CreditLimit limit) {
        return new GuaranteeResultResponse(applicationId, LimitApplicationStatus.APPROVED, limit.getId(),
                limit.getApprovedAmount(), limit.getStartDate(), limit.getEndDate());
    }

    public static GuaranteeResultResponse rejected(Long applicationId) {
        return new GuaranteeResultResponse(applicationId, LimitApplicationStatus.GUARANTEE_REJECTED,
                null, null, null, null);
    }
}
