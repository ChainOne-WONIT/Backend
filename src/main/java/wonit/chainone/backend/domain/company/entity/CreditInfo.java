package wonit.chainone.backend.domain.company.entity;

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
@Table(name = "credit_info")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CreditInfo extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "credit_info_id")
    private Long id;

    @Column(name = "company_id", nullable = false)
    private Long companyId;

    /** 정보 기준일. 기업마다 이 날짜가 가장 늦은 행을 최신 심사 정보로 봅니다. */
    @Column(name = "base_date")
    private LocalDate baseDate;

    @Column(name = "has_delinquency")
    private Boolean hasDelinquency;

    @Column(name = "has_tax_arrears")
    private Boolean hasTaxArrears;

    @Column(name = "has_rehabilitation")
    private Boolean hasRehabilitation;

    @Column(name = "business_years")
    private Integer businessYears;

    @Column(name = "revenue", precision = 19, scale = 2)
    private BigDecimal revenue;

    @Column(name = "delinquency_count")
    private Integer delinquencyCount;

    @Column(name = "has_bankruptcy")
    private Boolean hasBankruptcy;

    @Column(name = "total_equity", precision = 19, scale = 2)
    private BigDecimal totalEquity;

    @Column(name = "total_liabilities", precision = 19, scale = 2)
    private BigDecimal totalLiabilities;

    @Column(name = "alert_level")
    private String alertLevel;

    @Column(name = "total_assets", precision = 19, scale = 2)
    private BigDecimal totalAssets;

    @Column(name = "current_assets", precision = 19, scale = 2)
    private BigDecimal currentAssets;

    @Column(name = "cash", precision = 19, scale = 2)
    private BigDecimal cash;

    @Column(name = "receivable_accounts", precision = 19, scale = 2)
    private BigDecimal receivableAccounts;

    @Column(name = "inventories", precision = 19, scale = 2)
    private BigDecimal inventories;

    @Column(name = "current_liabilities", precision = 19, scale = 2)
    private BigDecimal currentLiabilities;

    @Column(name = "accounts_payable", precision = 19, scale = 2)
    private BigDecimal accountsPayable;

    @Column(name = "selling", precision = 19, scale = 2)
    private BigDecimal selling;

    @Column(name = "cost_of_sales", precision = 19, scale = 2)
    private BigDecimal costOfSales;

    @Builder
    public CreditInfo(
            Company company,
            LocalDate baseDate,
            Boolean hasDelinquency,
            Boolean hasTaxArrears,
            Boolean hasRehabilitation,
            Integer businessYears,
            BigDecimal revenue,
            Integer delinquencyCount,
            Boolean hasBankruptcy,
            BigDecimal totalEquity,
            BigDecimal totalLiabilities,
            String alertLevel,
            BigDecimal totalAssets,
            BigDecimal currentAssets,
            BigDecimal cash,
            BigDecimal receivableAccounts,
            BigDecimal inventories,
            BigDecimal currentLiabilities,
            BigDecimal accountsPayable,
            BigDecimal selling,
            BigDecimal costOfSales
    ) {
        if (company == null || company.getId() == null) {
            throw new IllegalArgumentException("A persisted company is required");
        }
        this.companyId = company.getId();
        this.baseDate = baseDate;
        this.hasDelinquency = hasDelinquency;
        this.hasTaxArrears = hasTaxArrears;
        this.hasRehabilitation = hasRehabilitation;
        this.businessYears = businessYears;
        this.revenue = revenue;
        this.delinquencyCount = delinquencyCount;
        this.hasBankruptcy = hasBankruptcy;
        this.totalEquity = totalEquity;
        this.totalLiabilities = totalLiabilities;
        this.alertLevel = alertLevel;
        this.totalAssets = totalAssets;
        this.currentAssets = currentAssets;
        this.cash = cash;
        this.receivableAccounts = receivableAccounts;
        this.inventories = inventories;
        this.currentLiabilities = currentLiabilities;
        this.accountsPayable = accountsPayable;
        this.selling = selling;
        this.costOfSales = costOfSales;
    }
}

