package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDateTime;
import java.util.List;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;

public record SignupApplicationDetailResponse(
        Long companyId, LocalDateTime createdAt, CompanyStatus status, String companyName,
        String businessNo, String ceoName, String industry, String postalCode, String address,
        String addressDetail, String contactName, String contactDepartmentPosition,
        String contactPhone, String contactEmail, String loginId, List<TermConsent> terms,
        NotificationPreferences notifications, List<SignupCheck> checks
) {
    public record TermConsent(Long termId, String termTitle, Boolean required, Boolean agreed) {
    }

    public record SignupCheck(String label, String result, Boolean ok) {
    }

    public record NotificationPreferences(Channels orderProgress, Channels riskAlert) {
        public record Channels(Boolean email, Boolean sms) {
        }
    }
}
