package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDateTime;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;

public record SignupRejectionResponse(
        Long companyId, CompanyStatus status, LocalDateTime decidedAt, String decidedBy, String rejectReason
) {
}
