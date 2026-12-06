package wonit.chainone.backend.domain.credit.entity;

import jakarta.persistence.*;
import java.util.Locale;
import java.util.Objects;
import java.util.UUID;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.enums.ReviewResult;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "limit_application", uniqueConstraints =
        @UniqueConstraint(name = "uk_limit_application_number", columnNames = "application_number"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LimitApplication extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "application_number", nullable = false, length = 35, updatable = false)
    private String applicationNumber;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_company_id", nullable = false)
    private Company supplierCompany;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private LimitApplicationStatus status;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "buyer_company_id", nullable = false)
    private Company buyerCompany;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id", nullable = false)
    private Account account;

    @Column(name = "credit_info_id", nullable = false)
    private Long creditInfoId;

    @Column(name = "basis_order_id")
    private Long basisOrderId;

    @Enumerated(EnumType.STRING)
    @Column(name = "system_result")
    private ReviewResult systemResult;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_result")
    private ReviewResult reviewResult;

    @Column(name = "exclude_reason", length = 500)
    private String excludeReason;

    @Builder
    public LimitApplication(
            Company supplierCompany,
            LimitApplicationStatus status,
            Company buyerCompany,
            Account account,
            CreditInfo creditInfo,
            Order basisOrder,
            ReviewResult systemResult,
            ReviewResult reviewResult,
            String excludeReason
    ) {
        if (supplierCompany == null || buyerCompany == null || account == null || creditInfo == null) {
            throw new IllegalArgumentException("Application references are required");
        }
        if (supplierCompany != account.getCompany()
                && (supplierCompany.getId() == null || !supplierCompany.getId().equals(account.getCompany().getId()))) {
            throw new IllegalArgumentException("Account must belong to the supplier");
        }
        if (creditInfo.getId() == null || !Objects.equals(supplierCompany.getId(), creditInfo.getCompanyId())) {
            throw new IllegalArgumentException("Credit info must belong to the supplier");
        }
        if (basisOrder != null && (basisOrder.getId() == null
                || !Objects.equals(supplierCompany.getId(), basisOrder.getSupplierId())
                || !Objects.equals(buyerCompany.getId(), basisOrder.getBuyerId()))) {
            throw new IllegalArgumentException("Basis order parties must match the application");
        }
        this.supplierCompany = supplierCompany;
        this.applicationNumber = "LA-" + UUID.randomUUID().toString().replace("-", "").toUpperCase(Locale.ROOT);
        this.status = status;
        this.buyerCompany = buyerCompany;
        this.account = account;
        this.creditInfoId = creditInfo.getId();
        this.basisOrderId = basisOrder == null ? null : basisOrder.getId();
        this.systemResult = systemResult;
        this.reviewResult = reviewResult;
        this.excludeReason = excludeReason;
    }

    public void applyGuaranteeResult(boolean approved) {
        if (status != LimitApplicationStatus.PENDING_GUARANTEE) {
            throw new IllegalStateException("Guarantee result can only be applied while pending guarantee");
        }
        this.status = approved ? LimitApplicationStatus.APPROVED : LimitApplicationStatus.GUARANTEE_REJECTED;
    }
}

