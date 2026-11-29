package wonit.chainone.backend.domain.loan.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "loan_repayment", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"loan_id", "order_payment_id"})
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LoanRepayment extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "principal_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal principalAmount;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "loan_id", nullable = false)
    private Loan loan;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_payment_id", nullable = false)
    private OrderPayment orderPayment;

    @Column(name = "interest_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal interestAmount;

    @Column(name = "repaid_at", nullable = false)
    private LocalDateTime repaidAt;

    @Builder
    public LoanRepayment(
            BigDecimal principalAmount,
            Loan loan,
            OrderPayment orderPayment,
            BigDecimal interestAmount,
            LocalDateTime repaidAt
    ) {
        if (loan == null || orderPayment == null || loan.getOrder() != orderPayment.getOrder()) {
            if (loan == null || orderPayment == null || loan.getOrder() == null
                    || orderPayment.getOrder() == null || loan.getOrder().getId() == null
                    || !loan.getOrder().getId().equals(orderPayment.getOrder().getId())) {
                throw new IllegalArgumentException("Repayment payment must belong to the loan order");
            }
        }
        this.principalAmount = principalAmount;
        this.loan = loan;
        this.orderPayment = orderPayment;
        this.interestAmount = interestAmount;
        this.repaidAt = repaidAt;
    }
}

