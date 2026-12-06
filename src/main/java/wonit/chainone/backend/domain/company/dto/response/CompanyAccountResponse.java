package wonit.chainone.backend.domain.company.dto.response;

import wonit.chainone.backend.domain.company.enums.CompanyStatus;

public record CompanyAccountResponse(
        Long companyId, String loginId, String businessNo, String companyName,
        CompanyStatus status, int loginFailCount, boolean locked
) {
}
