package wonit.chainone.backend.domain.company.dto.response;

import java.time.LocalDateTime;
import java.util.List;

public record CompanyAlertResponse(
        List<AlertItem> current,
        List<AlertItem> resolved
) {
    public record AlertItem(
            Long alertId,
            String companyName,
            String stage,
            List<String> reasons,
            String impact,
            LocalDateTime endAt
    ) {
    }
}
