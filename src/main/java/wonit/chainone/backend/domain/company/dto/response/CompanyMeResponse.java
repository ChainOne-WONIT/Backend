package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

public record CompanyMeResponse(
        Long companyId,
        String companyName,
        String businessNo,
        String ceoName,
        String industry,
        String address,
        String contactEmail,
        List<TermItem> terms,
        String loginId,
        LocalDateTime lastLoginAt,
        LocalDate passwordChangedAt
) {
    public record TermItem(Long termId, String termTitle, Boolean required, Boolean agreed,
                           LocalDateTime updatedAt) {
    }
}
