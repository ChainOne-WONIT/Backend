package wonit.chainone.backend.domain.company.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record CompanyAccountUnlockResponse(
        Long companyId, boolean locked, int loginFailCount,
        @Schema(description = "발급 응답에서만 확인할 수 있는 임시 비밀번호") String temporaryPassword
) {
    @Override
    public String toString() {
        return "CompanyAccountUnlockResponse[companyId=" + companyId + ", locked=" + locked
                + ", loginFailCount=" + loginFailCount + "]";
    }
}
