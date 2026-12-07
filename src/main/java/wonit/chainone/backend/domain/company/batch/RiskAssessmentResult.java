package wonit.chainone.backend.domain.company.batch;

import java.math.BigDecimal;
import wonit.chainone.backend.domain.company.enums.AlertStage;

/**
 * Processor가 AI 서버에서 받은 평가 결과를 Writer에 넘길 때 씁니다.
 *
 * @param riskScore AI 모델이 산출한 위험 점수
 * @param stage 점수를 경보 단계 기준(관심 40 · 주의 50 · 경보 60)으로 바꾼 단계
 */
public record RiskAssessmentResult(Long companyId, BigDecimal riskScore, AlertStage stage) {
    public static RiskAssessmentResult of(Long companyId, BigDecimal riskScore) {
        return new RiskAssessmentResult(companyId, riskScore, AlertStage.of(riskScore));
    }
}
