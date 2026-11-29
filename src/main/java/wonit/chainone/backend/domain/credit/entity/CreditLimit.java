package wonit.chainone.backend.domain.credit.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "credit_limit", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"limit_application_id"})
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CreditLimit extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @OneToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "limit_application_id", nullable = false)
    private LimitApplication limitApplication;

    @Column(name = "approved_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal approvedAmount;

    @Column(name = "used_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal usedAmount;

    @Column(name = "start_date", nullable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false)
    private LocalDate endDate;

    @Builder
    public CreditLimit(
            LimitApplication limitApplication,
            BigDecimal approvedAmount,
            BigDecimal usedAmount,
            LocalDate startDate,
            LocalDate endDate
    ) {
        this.limitApplication = limitApplication;
        this.approvedAmount = approvedAmount;
        this.usedAmount = usedAmount;
        this.startDate = startDate;
        this.endDate = endDate;
    }

    public void reserve(BigDecimal amount) {
        requirePositive(amount);
        if (usedAmount.add(amount).compareTo(approvedAmount) > 0) {
            throw new IllegalStateException("Credit limit exceeded");
        }
        usedAmount = usedAmount.add(amount);
    }

    public void release(BigDecimal principalAmount) {
        requirePositive(principalAmount);
        if (usedAmount.compareTo(principalAmount) < 0) {
            throw new IllegalStateException("Released amount exceeds used amount");
        }
        usedAmount = usedAmount.subtract(principalAmount);
    }

    private void requirePositive(BigDecimal amount) {
        if (amount == null || amount.signum() <= 0) {
            throw new IllegalArgumentException("Amount must be positive");
        }
    }
}

