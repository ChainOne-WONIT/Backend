package wonit.chainone.backend.domain.company.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.enums.Industry;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "company", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"business_number"}),
    @UniqueConstraint(columnNames = {"login_id"})
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Company extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "business_number", nullable = false)
    private String businessNumber;

    @Column(name = "login_id", nullable = false)
    private String loginId;

    @Column(name = "password", nullable = false)
    private String password;

    @Column(name = "company_name", nullable = false)
    private String companyName;

    @Column(name = "ceo_name")
    private String ceoName;

    @Enumerated(EnumType.STRING)
    @Column(name = "industry")
    private Industry industry;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    private CompanyStatus status;

    @Column(name = "login_fail_count")
    private Integer loginFailCount;

    @Column(name = "locked")
    private Boolean locked;

    @Column(name = "established_on")
    private LocalDate establishedOn;

    @Column(name = "operating_profit", precision = 19, scale = 2)
    private BigDecimal operatingProfit;

    @Column(name = "address")
    private String address;

    @Column(name = "postal_code")
    private String postalCode;

    @Column(name = "address_detail")
    private String addressDetail;

    @Column(name = "contact_name")
    private String contactName;

    @Column(name = "contact_department_position")
    private String contactDepartmentPosition;

    @Column(name = "contact_phone")
    private String contactPhone;

    @Column(name = "contact_email")
    private String contactEmail;

    @Column(name = "order_progress_email")
    private Boolean orderProgressEmail;

    @Column(name = "order_progress_sms")
    private Boolean orderProgressSms;

    @Column(name = "supply_chain_risk_email")
    private Boolean supplyChainRiskEmail;

    @Column(name = "supply_chain_risk_sms")
    private Boolean supplyChainRiskSms;

    @Column(name = "company_url")
    private String companyUrl;

    @Column(name = "stock_code")
    private String stockCode;

    @Column(name = "phone")
    private String phone;

    @Column(name = "report_code")
    private String reportCode;

    /** AI 위험평가 점수(0~100). 배치가 갱신하고, 경보와 신용위험 등급을 이 점수로 판단합니다. 평가 전이면 null */
    @Column(name = "alert_code")
    private Integer alertCode;

    @Builder
    public Company(
            String businessNumber,
            String loginId,
            String password,
            String companyName,
            String ceoName,
            Industry industry,
            CompanyStatus status,
            Integer loginFailCount,
            Boolean locked,
            LocalDate establishedOn,
            BigDecimal operatingProfit,
            String address,
            String postalCode,
            String addressDetail,
            String contactName,
            String contactDepartmentPosition,
            String contactPhone,
            String contactEmail,
            Boolean orderProgressEmail,
            Boolean orderProgressSms,
            Boolean supplyChainRiskEmail,
            Boolean supplyChainRiskSms,
            String companyUrl,
            String stockCode,
            String phone,
            String reportCode,
            Integer alertCode
    ) {
        this.businessNumber = businessNumber;
        this.loginId = loginId;
        this.password = password;
        this.companyName = companyName;
        this.ceoName = ceoName;
        this.industry = industry;
        this.status = status;
        this.loginFailCount = loginFailCount;
        this.locked = locked;
        this.establishedOn = establishedOn;
        this.operatingProfit = operatingProfit;
        this.address = address;
        this.postalCode = postalCode;
        this.addressDetail = addressDetail;
        this.contactName = contactName;
        this.contactDepartmentPosition = contactDepartmentPosition;
        this.contactPhone = contactPhone;
        this.contactEmail = contactEmail;
        this.orderProgressEmail = orderProgressEmail;
        this.orderProgressSms = orderProgressSms;
        this.supplyChainRiskEmail = supplyChainRiskEmail;
        this.supplyChainRiskSms = supplyChainRiskSms;
        this.companyUrl = companyUrl;
        this.stockCode = stockCode;
        this.phone = phone;
        this.reportCode = reportCode;
        this.alertCode = alertCode;
    }

    public void changePassword(String encodedPassword) {
        this.password = encodedPassword;
    }

    /** AI 위험평가 점수(0~100)로 alert_code를 갱신합니다. */
    public void updateAlertCode(int score) {
        this.alertCode = score;
    }
}
