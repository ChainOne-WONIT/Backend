package wonit.chainone.backend.domain.credit.model;

import java.math.BigDecimal;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;

public record CreditRiskAssessment(BigDecimal defaultProbability, GradeStatus gradeStatus) {
}
