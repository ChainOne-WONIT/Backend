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
    /**
     * gradeStatus와 score는 AI 위험평가 점수(0~100)로 정한다. stableBelow(주의 기준)·excludeFrom(위험 기준)도 점수 기준이다.
     * defaultProbability와 explanation은 신청 때 남은 등급 기록에서 가져오고, 기록이 없으면 null이다.
     */
    public record GradeInfo(BigDecimal defaultProbability, GradeStatus gradeStatus, Integer score,
                            String explanation, List<Factor> factors,
                            int stableBelow, int excludeFrom) { }
    public record Factor(String text, BigDecimal delta) { }
    public record OrderInfo(Long orderId, String orderNumber, String itemName,
                            BigDecimal orderAmount, LocalDate deliveryDueDate,
                            BigDecimal quantity, String deliveryLocation,
                            String orderStatus) { }
    public record DecisionInfo(String reason, Long employeeId, LocalDateTime decidedAt) { }
}
