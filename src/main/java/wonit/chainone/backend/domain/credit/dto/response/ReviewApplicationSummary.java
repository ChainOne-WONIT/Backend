package wonit.chainone.backend.domain.credit.dto.response;

import java.time.LocalDateTime;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;

public record ReviewApplicationSummary(
        Long applicationId,
        String applicationNumber,
        Long companyId,
        String companyName,
        String buyerCompanyName,
        LocalDateTime appliedAt,
        GradeStatus gradeStatus,
        LimitApplicationStatus status
) {
}
