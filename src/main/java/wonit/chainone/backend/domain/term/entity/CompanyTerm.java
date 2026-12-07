package wonit.chainone.backend.domain.term.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "company_term", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"company_id", "term_id"})
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class CompanyTerm extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "term_id", nullable = false)
    private Term term;

    @Column(name = "is_agreed", nullable = false)
    private Boolean agreed;

    @Column(name = "content")
    private String content;

    @Builder
    public CompanyTerm(
            Company company,
            Term term,
            Boolean agreed,
            String content
    ) {
        this.company = company;
        this.term = term;
        this.agreed = agreed;
        this.content = content;
    }

    // 선택 동의를 바꾼다. 필수 약관인지는 호출하는 쪽에서 확인한다
    public void changeAgreement(boolean agreed) {
        this.agreed = agreed;
    }
}

