package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDateTime;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;

public record SignupApplicationSummaryResponse(
        Long companyId, String companyName, String loginId, String businessNo, String ceoName,
        String industry, LocalDateTime createdAt, OptionalConsents optionalConsents,
        CompanyStatus status, LocalDateTime decidedAt, String decidedBy, String rejectReason
) {
    public record OptionalConsents(Boolean financialInfo, Boolean creditInfo) {
    }
}
