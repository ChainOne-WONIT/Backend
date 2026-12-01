package wonit.chainone.backend.domain.credit.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import org.springframework.stereotype.Component;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;

/**
 * 규칙 기반 부실확률 모델. 계수는 설계값이며 같은 입력에는 항상 같은 결과를 낸다.
 * LLM은 이 계산에 관여하지 않는다.
 */
@Component
public class CreditRiskModel {
    // 공지·규정: 예측 부실확률이 4% 미만이면 안정, 8% 이상이면 제외
    public static final double STABLE_LIMIT = 0.04;
    public static final double EXCLUDED_LIMIT = 0.08;

    private static final double INTERCEPT = -4.6;
    private static final double DEBT_RATIO_OVER_100 = 0.6;   // 부채비율 100% 초과분(배수)당
    private static final double DELINQUENCY_COUNT = 0.5;     // 연체 1회당
    private static final double CURRENT_DELINQUENCY = 1.5;   // 현재 연체 중
    private static final double TAX_ARREARS = 1.2;           // 세금 체납
    private static final double BUSINESS_YEAR = -0.02;       // 업력 1년당 (최대 30년)
    private static final double YOUNG_BUSINESS = 0.4;        // 업력 3년 미만
    private static final double REVENUE_DECLINE = 2.0;       // 매출 감소율(비율)당

    public CreditRiskAssessment assess(CreditInfo current, CreditInfo previous) {
        double z = INTERCEPT;

        Double debtRatio = debtRatio(current);
        if (debtRatio != null) {
            z += DEBT_RATIO_OVER_100 * Math.max(0, debtRatio - 1.0);
        }
        if (current.getDelinquencyCount() != null) {
            z += DELINQUENCY_COUNT * current.getDelinquencyCount();
        }
        if (Boolean.TRUE.equals(current.getHasDelinquency())) {
            z += CURRENT_DELINQUENCY;
        }
        if (Boolean.TRUE.equals(current.getHasTaxArrears())) {
            z += TAX_ARREARS;
        }
        Integer years = current.getBusinessYears();
        if (years != null) {
            z += BUSINESS_YEAR * Math.min(years, 30);
            if (years < 3) {
                z += YOUNG_BUSINESS;
            }
        }
        Double growth = revenueGrowth(current, previous);
        if (growth != null && growth < 0) {
            z += REVENUE_DECLINE * -growth;
        }

        double probability = 1.0 / (1.0 + Math.exp(-z));
        return new CreditRiskAssessment(
                BigDecimal.valueOf(probability).setScale(6, RoundingMode.HALF_UP),
                status(current, probability));
    }

    /**
     * 부실확률을 0~100 위험 점수로 바꾼다. 높을수록 위험하다.
     * 안정 기준(4%)이 50점, 제외 기준(8%)이 75점, 20% 이상이 100점이 되도록 구간별로 선형 변환한다.
     */
    public static int toScore(BigDecimal defaultProbability) {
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

    static Double debtRatio(CreditInfo info) {
        if (info == null || info.getTotalLiabilities() == null || info.getTotalEquity() == null
                || info.getTotalEquity().signum() <= 0) {
            return null;
        }
        return info.getTotalLiabilities().doubleValue() / info.getTotalEquity().doubleValue();
    }

    static Double revenueGrowth(CreditInfo current, CreditInfo previous) {
        if (previous == null || current.getRevenue() == null || previous.getRevenue() == null
                || previous.getRevenue().signum() <= 0) {
            return null;
        }
        return (current.getRevenue().doubleValue() - previous.getRevenue().doubleValue())
                / previous.getRevenue().doubleValue();
    }

    private GradeStatus status(CreditInfo current, double probability) {
        // 부도·회생 이력은 확률과 관계없이 제외한다.
        if (Boolean.TRUE.equals(current.getHasBankruptcy()) || Boolean.TRUE.equals(current.getHasRehabilitation())) {
            return GradeStatus.EXCLUDED;
        }
        if (probability < STABLE_LIMIT) {
            return GradeStatus.STABLE;
        }
        return probability < EXCLUDED_LIMIT ? GradeStatus.WATCH : GradeStatus.EXCLUDED;
    }
}
