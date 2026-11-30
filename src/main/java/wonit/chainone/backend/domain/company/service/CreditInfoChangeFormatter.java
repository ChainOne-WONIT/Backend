package wonit.chainone.backend.domain.company.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import wonit.chainone.backend.domain.company.dto.response.CreditInfoResponse;
import wonit.chainone.backend.domain.company.entity.CreditInfo;

/**
 * 수정 전후 심사 정보를 비교해 화면의 "수정 내용" 문구를 만듭니다. 예: "세금 체납 없음 → 있음, 부채비율 190% → 210%"
 */
final class CreditInfoChangeFormatter {
    private static final BigDecimal HUNDRED_MILLION = BigDecimal.valueOf(100_000_000);

    private CreditInfoChangeFormatter() {
    }

    static String describe(CreditInfo before, CreditInfo after) {
        if (after == null) {
            return "수정 대상 정보 없음";
        }
        if (before == null) {
            return "최초 입력";
        }
        List<String> changes = new ArrayList<>();
        addIfChanged(changes, "업력", years(before.getBusinessYears()), years(after.getBusinessYears()));
        addIfChanged(changes, "매출", hundredMillion(before.getRevenue()), hundredMillion(after.getRevenue()));
        addIfChanged(changes, "부채비율",
                percent(CreditInfoResponse.debtRatio(before.getTotalLiabilities(), before.getTotalEquity())),
                percent(CreditInfoResponse.debtRatio(after.getTotalLiabilities(), after.getTotalEquity())));
        addIfChanged(changes, "현재 연체", flag(before.getHasDelinquency()), flag(after.getHasDelinquency()));
        addIfChanged(changes, "세금 체납", flag(before.getHasTaxArrears()), flag(after.getHasTaxArrears()));
        addIfChanged(changes, "부도·회생", flag(bankruptcy(before)), flag(bankruptcy(after)));
        return changes.isEmpty() ? "변경 없음" : String.join(", ", changes);
    }

    private static void addIfChanged(List<String> changes, String label, String before, String after) {
        if (!Objects.equals(before, after)) {
            changes.add(label + " " + before + " → " + after);
        }
    }

    private static String years(Integer years) {
        return years == null ? "-" : years + "년";
    }

    private static String hundredMillion(BigDecimal amount) {
        if (amount == null) {
            return "-";
        }
        return amount.divide(HUNDRED_MILLION, 1, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString() + "억";
    }

    private static String percent(BigDecimal ratio) {
        return ratio == null ? "-" : ratio.stripTrailingZeros().toPlainString() + "%";
    }

    private static String flag(boolean value) {
        return value ? "있음" : "없음";
    }

    private static String flag(Boolean value) {
        return flag(Boolean.TRUE.equals(value));
    }

    private static boolean bankruptcy(CreditInfo creditInfo) {
        return Boolean.TRUE.equals(creditInfo.getHasBankruptcy())
                || Boolean.TRUE.equals(creditInfo.getHasRehabilitation());
    }
}
