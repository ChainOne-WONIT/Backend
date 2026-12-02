package wonit.chainone.backend.domain.credit.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;

public record CompanyGradeResponse(
        Long gradeId,
        GradeStatus gradeStatus,
        BigDecimal defaultProbability,
        Integer score,
        LocalDateTime calculatedAt,
        GradeTriggerType triggerType,
        List<Reason> reasons
) {
    // kind: warn = 위험을 높인 항목, good = 낮춘 항목
    public record Reason(String text, String kind) {
    }
}
