package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDateTime;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;

public record CompanySignupResponse(
        Long companyId,
        String loginId,
        String companyName,
        String businessNumber,
        LocalDateTime appliedAt,
        CompanyStatus status
) {
}
