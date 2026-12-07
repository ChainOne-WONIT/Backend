package wonit.chainone.backend.domain.credit.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.enums.ReviewResult;

public record ReviewApplicationDetailResponse(
        Long limitApplicationId,
        String supplierCompanyName,
        String buyerCompanyName,
        LocalDateTime createdAt,
        LimitApplicationStatus status,
        AccountInfo account,
        int consentCount,
        LocalDateTime consentAgreedAt,
        List<Check> checks,
        GradeInfo grade,
        OrderInfo order,
        String chainTier,
        List<String> chainPath,
        ReviewResult systemResult,
        ReviewResult reviewResult,
        DecisionInfo decision,
        /** NEW 신규 심사 · RE 재심사 */
        String reviewKind
) {
    public record AccountInfo(String bankCode, String accountCode) { }
    public record Check(String label, Boolean ok, String source) { }
    public record GradeInfo(BigDecimal defaultProbability, GradeStatus gradeStatus,
                            String explanation, List<Factor> factors,
                            int stableBelow, int excludeFrom) { }
    public record Factor(String text, BigDecimal delta) { }
    public record OrderInfo(Long orderId, String orderNumber, String itemName,
                            BigDecimal orderAmount, LocalDate deliveryDueDate,
                            BigDecimal quantity, String deliveryLocation,
                            String orderStatus) { }
    public record DecisionInfo(String reason, Long employeeId, LocalDateTime decidedAt) { }
}
