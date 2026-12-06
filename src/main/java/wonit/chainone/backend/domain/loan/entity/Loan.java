package wonit.chainone.backend.domain.loan.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "loan")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Loan extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "loan_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal loanAmount;

    @Column(name = "loan_execution_date")
    private LocalDate loanExecutionDate;

    @Column(name = "loan_expiration_date")
    private LocalDate loanExpirationDate;

    @Column(name = "loan_interest_rate", precision = 10, scale = 6)
    private BigDecimal loanInterestRate;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "employee_id")
    private Employee employee;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "credit_limit_id", nullable = false)
    private CreditLimit creditLimit;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private LoanStatus status;

    @Column(name = "review_reason")
    private String reviewReason;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_status", nullable = false)
    private LoanReviewStatus reviewStatus;

    @Builder
    public Loan(
            BigDecimal loanAmount,
            LocalDate loanExecutionDate,
            LocalDate loanExpirationDate,
            BigDecimal loanInterestRate,
            Order order,
            Employee employee,
            CreditLimit creditLimit,
            LoanStatus status,
            String reviewReason,
            LoanReviewStatus reviewStatus
    ) {
        if (order == null || creditLimit == null) {
            throw new IllegalArgumentException("Order and credit limit are required");
        }
        var application = creditLimit.getLimitApplication();
        // 한도는 기업 하나에 하나: 발주처(구매 기업)와 관계없이 그 기업이 받은 발주면 된다
        if (!sameCompany(order.getSupplier(), application.getSupplierCompany())) {
            throw new IllegalArgumentException("Order supplier must own the credit limit");
        }
        this.loanAmount = loanAmount;
        this.loanExecutionDate = loanExecutionDate;
        this.loanExpirationDate = loanExpirationDate;
        this.loanInterestRate = loanInterestRate;
        this.order = order;
        this.employee = employee;
        this.creditLimit = creditLimit;
        this.status = status;
        this.reviewReason = reviewReason;
        this.reviewStatus = reviewStatus;
    }

    // 심사 대기 중인 신청을 사유와 함께 거절한다. status는 정해진 거절 값이 없어 그대로 둔다
    public void reject(Employee reviewer, String reason) {
        if (reviewStatus != LoanReviewStatus.PENDING) {
            throw new IllegalStateException("Only loans under review can be rejected");
        }
        this.employee = reviewer;
        this.reviewStatus = LoanReviewStatus.REJECTED;
        this.reviewReason = reason;
    }

    // 승인 대기 중인 신청을 사유와 함께 보류한다. 보류한 대출도 나중에 승인할 수 있다
    public void hold(Employee reviewer, String reason) {
        if (status != LoanStatus.REQUESTED || reviewStatus != LoanReviewStatus.PENDING) {
            throw new IllegalStateException("Only requested loans can be held");
        }
        this.employee = reviewer;
        this.status = LoanStatus.HOLD;
        this.reviewReason = reason;
    }

    // 실행 중인 대출에 금액을 더 빌린다. 한도 차감은 호출하는 쪽에서 한다
    public void increase(BigDecimal amount) {
        if (status != LoanStatus.EXECUTED) {
            throw new IllegalStateException("Only executed loans can be increased");
        }
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
        this.loanAmount = loanAmount.add(amount);
    }

    // 발주 대금이 입금되면 그 대금으로 대출을 갚는다
    public void repay() {
        if (status != LoanStatus.EXECUTED && status != LoanStatus.OVERDUE) {
            throw new IllegalStateException("Only executed or overdue loans can be repaid");
        }
        this.status = LoanStatus.REPAID;
    }

    // 승인 대기·보류 중인 대출인지
    public boolean isAwaitingApproval() {
        return status == LoanStatus.REQUESTED || status == LoanStatus.HOLD;
    }

    // 승인하면 바로 실행된다
    public void approveAndExecute(Employee approver, LocalDate executionDate, LocalDate expirationDate) {
        if (!isAwaitingApproval()) {
            throw new IllegalStateException("Only requested or held loans can be approved");
        }
        this.employee = approver;
        this.status = LoanStatus.EXECUTED;
        this.reviewStatus = LoanReviewStatus.APPROVED;
        this.loanExecutionDate = executionDate;
        this.loanExpirationDate = expirationDate;
    }

    private static boolean sameCompany(wonit.chainone.backend.domain.company.entity.Company first,
                                       wonit.chainone.backend.domain.company.entity.Company second) {
        return first == second || (first != null && second != null && first.getId() != null
                && first.getId().equals(second.getId()));
    }
}

