package wonit.chainone.backend.domain.credit.model;

import java.math.BigDecimal;

/**
 * 부실확률을 화면 게이지용 0~100 위험 점수로 바꾼다. 높을수록 위험하다.
 * 공지·규정의 안정 기준(4%)이 50점, 제외 기준(8%)이 75점, 20% 이상이 100점이 되도록 구간별로 선형 변환한다.
 */
public final class RiskScore {
    public static final double STABLE_LIMIT = 0.04;
    public static final double EXCLUDED_LIMIT = 0.08;

    private RiskScore() {
    }

    public static int of(BigDecimal defaultProbability) {
        double p = defaultProbability.doubleValue();
        double score;
        if (p <= STABLE_LIMIT) {
            score = p / STABLE_LIMIT * 50;
        } else if (p <= EXCLUDED_LIMIT) {
            score = 50 + (p - STABLE_LIMIT) / (EXCLUDED_LIMIT - STABLE_LIMIT) * 25;
        } else {
            score = 75 + Math.min(1.0, (p - EXCLUDED_LIMIT) / 0.12) * 25;
        }
        return (int) Math.max(0, Math.min(100, Math.round(score)));
    }
}
