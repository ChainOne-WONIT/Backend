package wonit.chainone.backend.domain.credit.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;

public record CreditRiskResponse(
        int score,
        GradeStatus gradeStatus,
        BigDecimal defaultProbability,
        LocalDateTime calculatedAt,
        List<CreditRiskFactorResponse> factors
) {
}
