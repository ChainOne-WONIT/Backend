package wonit.chainone.backend.domain.credit.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.enums.ReviewResult;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "limit_application")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class LimitApplication extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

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

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "credit_info_id", nullable = false)
    private CreditInfo creditInfo;

    @Enumerated(EnumType.STRING)
    @Column(name = "system_result")
    private ReviewResult systemResult;

    @Enumerated(EnumType.STRING)
    @Column(name = "review_result")
    private ReviewResult reviewResult;

    @Builder
    public LimitApplication(
            Company supplierCompany,
            LimitApplicationStatus status,
            Company buyerCompany,
            Account account,
            CreditInfo creditInfo,
            ReviewResult systemResult,
            ReviewResult reviewResult
    ) {
        if (supplierCompany == null || buyerCompany == null || account == null || creditInfo == null) {
            throw new IllegalArgumentException("Application references are required");
        }
        if (supplierCompany != account.getCompany()
                && (supplierCompany.getId() == null || !supplierCompany.getId().equals(account.getCompany().getId()))) {
            throw new IllegalArgumentException("Account must belong to the supplier");
        }
        if (supplierCompany != creditInfo.getCompany()
                && (supplierCompany.getId() == null || !supplierCompany.getId().equals(creditInfo.getCompany().getId()))) {
            throw new IllegalArgumentException("Credit info must belong to the supplier");
        }
        this.supplierCompany = supplierCompany;
        this.status = status;
        this.buyerCompany = buyerCompany;
        this.account = account;
        this.creditInfo = creditInfo;
        this.systemResult = systemResult;
        this.reviewResult = reviewResult;
    }
}

