package wonit.chainone.backend.domain.account.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "account", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"bank_code", "account_code"})
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Account extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "bank_code", nullable = false)
    private String bankCode;

    @Column(name = "account_code", nullable = false)
    private String accountCode;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Builder
    public Account(
            String bankCode,
            String accountCode,
            Company company
    ) {
        this.bankCode = bankCode;
        this.accountCode = accountCode;
        this.company = company;
    }
}

