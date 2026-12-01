package wonit.chainone.backend.domain.credit.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.enums.ReviewResult;

public record ReviewApplicationDetailResponse(
        Long applicationId,
        String applicationNumber,
        LocalDateTime appliedAt,
        LimitApplicationStatus status,
        ReviewResult systemResult,
        ReviewResult reviewResult,
        CompanyInfo applicant,
        CompanyInfo buyer,
        CreditSnapshot creditSnapshot
) {
    public record CompanyInfo(Long companyId, String companyName, String businessNumber) {
    }

    public record CreditSnapshot(
            Long creditInfoId,
            Boolean hasDelinquency,
            Boolean hasTaxArrears,
            Boolean hasBankruptcy,
            BigDecimal revenue,
            BigDecimal totalAssets,
            BigDecimal totalLiabilities,
            String alertLevel
    ) {
    }
}
