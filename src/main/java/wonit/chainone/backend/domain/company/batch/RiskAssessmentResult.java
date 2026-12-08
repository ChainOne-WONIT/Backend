package wonit.chainone.backend.domain.company.batch;

import java.math.BigDecimal;
import java.math.RoundingMode;

/**
 * Processor가 AI 서버에서 받은 평가 결과를 Writer에 넘길 때 씁니다.
 *
 * @param score AI 모델이 산출한 위험 점수를 소수 첫째 자리에서 반올림하고 0~100으로 자른 값
 */
public record RiskAssessmentResult(Long companyId, int score) {
    static final int MIN_SCORE = 0;
    static final int MAX_SCORE = 100;

    public static RiskAssessmentResult of(Long companyId, BigDecimal riskScore) {
        int rounded = riskScore.setScale(0, RoundingMode.HALF_UP).intValue();
        return new RiskAssessmentResult(companyId, Math.max(MIN_SCORE, Math.min(MAX_SCORE, rounded)));
    }
}
