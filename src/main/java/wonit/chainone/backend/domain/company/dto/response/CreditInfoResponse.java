package wonit.chainone.backend.domain.company.dto.response;

import java.math.BigDecimal;
import java.math.RoundingMode;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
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
        boolean hasDelinquency,
        boolean hasTaxArrears,
        boolean closed,
        boolean hasBankruptcy
) {
    private static final BigDecimal PERCENT = BigDecimal.valueOf(100);

    public static CreditInfoResponse of(CreditInfo creditInfo, Grade grade) {
        return new CreditInfoResponse(
                creditInfo.getId(),
                creditInfo.getCompany().getId(),
                creditInfo.getCompany().getCompanyName(),
                grade == null ? null : grade.getGradeStatus(),
                grade == null ? null : grade.getDefaultProbability(),
                creditInfo.getBusinessYears(),
                creditInfo.getRevenue(),
                debtRatio(creditInfo.getTotalLiabilities(), creditInfo.getTotalEquity()),
                isTrue(creditInfo.getHasDelinquency()),
                isTrue(creditInfo.getHasTaxArrears()),
                // credit_info에 휴·폐업 칼럼이 아직 없어 false로 반환합니다.
                false,
                isTrue(creditInfo.getHasBankruptcy()) || isTrue(creditInfo.getHasRehabilitation())
        );
    }

    /** 부채비율(%) = 부채총계 ÷ 자본총계 × 100. 값이 없거나 자본총계가 0이면 null입니다. */
    private static BigDecimal debtRatio(BigDecimal totalLiabilities, BigDecimal totalEquity) {
        if (totalLiabilities == null || totalEquity == null || totalEquity.signum() == 0) {
            return null;
        }
        return totalLiabilities.multiply(PERCENT).divide(totalEquity, 2, RoundingMode.HALF_UP);
    }

    private static boolean isTrue(Boolean value) {
        return Boolean.TRUE.equals(value);
    }
}
