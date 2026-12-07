package wonit.chainone.backend.domain.credit.dto.response;

import java.time.LocalDateTime;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;

public record ReviewDashboardApplicationSummary(
        Long applicationId,
        String applicationNumber,
        Long companyId,
        String companyName,
        String buyerCompanyName,
        LocalDateTime appliedAt,
        GradeStatus gradeStatus,
        LimitApplicationStatus status,
        /** NEW 신규 심사 · RE 재심사 */
        String reviewKind
) { }
