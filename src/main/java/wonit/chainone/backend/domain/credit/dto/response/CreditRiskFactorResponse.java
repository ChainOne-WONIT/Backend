package wonit.chainone.backend.domain.credit.dto.response;

import wonit.chainone.backend.domain.credit.enums.RiskFactorType;

public record CreditRiskFactorResponse(RiskFactorType type, String message) {
}
