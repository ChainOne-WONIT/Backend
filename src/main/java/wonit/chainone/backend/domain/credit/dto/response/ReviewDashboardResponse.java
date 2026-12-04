package wonit.chainone.backend.domain.credit.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.log.enums.LogActionType;

public record ReviewDashboardResponse(
        LocalDateTime asOf,
        StatusCounts statusCounts,
        WorkQueueCounts workQueueCounts,
        List<ReviewDashboardApplicationSummary> pendingApplications,
        List<RiskCompany> riskCompanies,
        Capacity capacity,
        List<RecentAction> recentActions
) {
    public record StatusCounts(
            long total,
            long submitted,
            long reviewing,
            long pendingGuarantee,
            long approved,
            long rejected
    ) {
    }

    public record WorkQueueCounts(
            long pendingLoanApprovals,
            long pendingCompanySignups,
            long activeRiskCompanies,
            long processedToday
    ) {
    }

    public record RiskCompany(
            Long companyId,
            String companyName,
            BigDecimal score,
            GradeStatus gradeStatus,
            String reasons
    ) {
    }

    public record Capacity(
            String currency,
            BigDecimal guaranteeSupplyTotal,
            BigDecimal approvedLimitTotal,
            BigDecimal usedLimitTotal,
            BigDecimal outstandingLoanPrincipal,
            BigDecimal remainingGuaranteeSupply
    ) {
    }

    public record RecentAction(
            Long logId,
            LocalDateTime occurredAt,
            LogActionType actionType,
            Long targetId,
            String reason
    ) {
    }
}
