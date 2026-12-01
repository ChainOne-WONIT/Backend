package wonit.chainone.backend.domain.credit.model;

import wonit.chainone.backend.domain.credit.enums.RiskFactorType;

/**
 * 신용위험 평가에 영향을 준 항목 하나.
 * templateMessage는 규칙으로 만든 문장이며, LLM 문장이 검증을 통과하지 못하면 그대로 사용한다.
 */
public record RiskFactor(String code, RiskFactorType type, String templateMessage) {
}
