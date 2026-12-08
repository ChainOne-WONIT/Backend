package wonit.chainone.backend.domain.loan.dto.response;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.order.entity.Order;

/**
 * 대출 상세. 대금 수령 계좌는 한도 신청에 등록된 계좌이고, 등급은 신청 기업의 최신 등급입니다.
 * 확인 항목·건별 한도 비율·발주 체인 경로·경보 단계는 기준이 정해진 뒤 추가합니다.
 */
public record LoanDetailResponse(
        Long loanId,
        String companyName,
        LocalDateTime createdAt,
        BigDecimal loanAmount,
        LoanStatus status,
        LoanReviewStatus reviewStatus,
        String reviewReason,
        BigDecimal loanInterestRate,
        LocalDate loanExecutionDate,
        LocalDate loanExpirationDate,
        String employeeName,
        AccountInfo account,
        OrderInfo order,
        CreditLimitInfo creditLimit,
        GradeStatus gradeStatus
) {
    public record AccountInfo(String bankCode, String accountCode) {
    }

    public record OrderInfo(
            Long orderId,
            String orderNumber,
            String itemName,
            BigDecimal orderAmount,
            String orderStatus,
            LocalDate deliveryDueDate
    ) {
    }

    public record CreditLimitInfo(Long creditLimitId, BigDecimal approvedAmount, BigDecimal usedAmount) {
    }

    /** 등급은 공급 기업의 AI 위험평가 점수(alert_code)로 정한다. 평가 전이면 null */
    public static LoanDetailResponse of(Loan loan, Order order, Company supplier) {
        CreditLimit creditLimit = loan.getCreditLimit();
        Account account = creditLimit.getLimitApplication().getAccount();
        return new LoanDetailResponse(
                loan.getId(),
                supplier.getCompanyName(),
                loan.getCreatedAt(),
                loan.getLoanAmount(),
                loan.getStatus(),
                loan.getReviewStatus(),
                loan.getReviewReason(),
                loan.getLoanInterestRate(),
                loan.getLoanExecutionDate(),
                loan.getLoanExpirationDate(),
                loan.getEmployee() == null ? null : loan.getEmployee().getName(),
                account == null ? null : new AccountInfo(account.getBankCode(), account.getAccountCode()),
                new OrderInfo(order.getId(), order.getOrderNumber(), order.getItemName(), order.getOrderAmount(),
                        order.getOrderStatus(), order.getDeliveryDueDate()),
                new CreditLimitInfo(creditLimit.getId(), creditLimit.getApprovedAmount(), creditLimit.getUsedAmount()),
                AlertStage.gradeOf(supplier.getAlertCode())
        );
    }
}
