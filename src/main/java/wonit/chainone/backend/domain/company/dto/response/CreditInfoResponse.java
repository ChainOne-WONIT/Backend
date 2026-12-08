package wonit.chainone.backend.domain.company.dto.response;

import java.math.BigDecimal;
import java.math.RoundingMode;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;

public record CreditInfoResponse(
        Long creditInfoId,
        Long companyId,
        String companyName,
        GradeStatus gradeStatus,
        BigDecimal defaultProbability,
        Integer businessYears,
        BigDecimal revenue,
        BigDecimal debtRatio,
        Boolean hasDelinquency,
        Boolean hasTaxArrears,
        Boolean hasBankruptcy
) {
    private static final BigDecimal PERCENT = BigDecimal.valueOf(100);

    /** 등급은 AI 위험평가 점수(company.alert_code)로 정하고, 추정 부실확률은 최근 등급 기록에서 가져온다 */
    public static CreditInfoResponse of(CreditInfo creditInfo, Company company, Grade grade) {
        return new CreditInfoResponse(
                creditInfo.getId(),
                creditInfo.getCompanyId(),
                company.getCompanyName(),
                AlertStage.gradeOf(company.getAlertCode()),
                grade == null ? null : grade.getDefaultProbability(),
                creditInfo.getBusinessYears(),
                creditInfo.getRevenue(),
                debtRatio(creditInfo.getTotalLiabilities(), creditInfo.getTotalEquity()),
                creditInfo.getHasDelinquency(),
                creditInfo.getHasTaxArrears(),
                bankruptcyOrRehabilitation(creditInfo.getHasBankruptcy(), creditInfo.getHasRehabilitation())
        );
    }

    /**
     * 부채비율(%) = 부채총계 ÷ 자본총계 × 100.
     * 값이 없거나 자본총계가 0 이하(완전자본잠식)이면 비율이 의미가 없으므로 null입니다.
     */
    public static BigDecimal debtRatio(BigDecimal totalLiabilities, BigDecimal totalEquity) {
        if (totalLiabilities == null || totalEquity == null || totalEquity.signum() <= 0) {
            return null;
        }
        return totalLiabilities.multiply(PERCENT).divide(totalEquity, 2, RoundingMode.HALF_UP);
    }

    /**
     * 부도와 회생 이력을 하나로 합칩니다. 하나라도 있으면 true, 둘 다 없으면 false,
     * 그 밖에 확인되지 않은 값(null)이 섞여 있으면 null(미확인)입니다.
     */
    private static Boolean bankruptcyOrRehabilitation(Boolean hasBankruptcy, Boolean hasRehabilitation) {
        if (Boolean.TRUE.equals(hasBankruptcy) || Boolean.TRUE.equals(hasRehabilitation)) {
            return true;
        }
        if (Boolean.FALSE.equals(hasBankruptcy) && Boolean.FALSE.equals(hasRehabilitation)) {
            return false;
        }
        return null;
    }
}
