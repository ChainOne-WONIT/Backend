package wonit.chainone.backend.domain.credit.model;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import org.springframework.stereotype.Component;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.credit.enums.RiskFactorType;

/**
 * 신용정보 스냅샷(현재, 직전)을 비교해 화면에 보여줄 평가 근거를 규칙으로 뽑는다.
 */
@Component
public class CreditRiskFactorExtractor {
    static final int MAX_FACTORS = 4;
    private static final double DEBT_RATIO_CHANGE = 0.05;  // 5%p 이상 변하면 표시
    private static final double HIGH_DEBT_RATIO = 2.0;     // 직전 정보가 없을 때 200% 이상이면 표시
    private static final double REVENUE_CHANGE = 0.03;     // 3% 이상 변하면 표시

    public List<RiskFactor> extract(CreditInfo current, CreditInfo previous) {
        List<RiskFactor> factors = new ArrayList<>();

        Double debt = CreditRiskModel.debtRatio(current);
        Double previousDebt = CreditRiskModel.debtRatio(previous);
        if (debt != null && previousDebt != null) {
            if (debt - previousDebt >= DEBT_RATIO_CHANGE) {
                factors.add(negative("DEBT_RATIO_INCREASED", "부채비율이 상승했습니다. (%d%% → %d%%)"
                        .formatted(percent(previousDebt), percent(debt))));
            } else if (previousDebt - debt >= DEBT_RATIO_CHANGE) {
                factors.add(positive("DEBT_RATIO_DECREASED", "부채비율이 낮아졌습니다. (%d%% → %d%%)"
                        .formatted(percent(previousDebt), percent(debt))));
            }
        } else if (debt != null && debt >= HIGH_DEBT_RATIO) {
            factors.add(negative("HIGH_DEBT_RATIO", "부채비율이 %d%%로 높은 편입니다.".formatted(percent(debt))));
        }

        Double growth = CreditRiskModel.revenueGrowth(current, previous);
        if (growth != null && growth <= -REVENUE_CHANGE) {
            factors.add(negative("REVENUE_DECREASED",
                    "최근 매출액이 직전 신용정보 대비 %d%% 감소했습니다.".formatted(percent(-growth))));
        } else if (growth != null && growth >= REVENUE_CHANGE) {
            factors.add(positive("REVENUE_INCREASED",
                    "최근 매출액이 직전 신용정보 대비 %d%% 증가했습니다.".formatted(percent(growth))));
        }

        if (Boolean.TRUE.equals(current.getHasTaxArrears())) {
            factors.add(negative("TAX_ARREARS", "세금 체납 이력이 있습니다."));
        }

        int delinquencyCount = current.getDelinquencyCount() == null ? 0 : current.getDelinquencyCount();
        boolean delinquent = Boolean.TRUE.equals(current.getHasDelinquency());
        if (delinquent) {
            factors.add(negative("CURRENT_DELINQUENCY", "현재 연체 중인 거래가 있습니다."));
        } else if (delinquencyCount > 0) {
            factors.add(negative("DELINQUENCY_HISTORY", "연체 이력이 %d회 있습니다.".formatted(delinquencyCount)));
        }

        Integer years = current.getBusinessYears();
        if (years != null && years >= 10 && delinquencyCount == 0 && !delinquent) {
            factors.add(positive("LONG_HISTORY_NO_DELINQUENCY",
                    "업력 %d년, 연체 없이 거래를 이어 오고 있습니다.".formatted(years)));
        } else if (years != null && years < 3) {
            factors.add(negative("SHORT_HISTORY", "업력이 %d년으로 짧은 편입니다.".formatted(years)));
        }

        // 위험 요인을 먼저 보여준다. 정렬은 안정적이라 같은 종류 안에서는 위 순서를 유지한다.
        return factors.stream()
                .sorted(Comparator.comparing(factor -> factor.type() == RiskFactorType.POSITIVE))
                .limit(MAX_FACTORS)
                .toList();
    }

    private static int percent(double ratio) {
        return (int) Math.round(ratio * 100);
    }

    private static RiskFactor negative(String code, String message) {
        return new RiskFactor(code, RiskFactorType.NEGATIVE, message);
    }

    private static RiskFactor positive(String code, String message) {
        return new RiskFactor(code, RiskFactorType.POSITIVE, message);
    }
}
