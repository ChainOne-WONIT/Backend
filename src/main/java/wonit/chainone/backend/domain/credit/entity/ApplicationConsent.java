package wonit.chainone.backend.domain.credit.entity;

import jakarta.persistence.*;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "application_consent", uniqueConstraints = {
    @UniqueConstraint(columnNames = {"limit_application_id", "term_id"})
})
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class ApplicationConsent extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "agreed_at", nullable = false)
    private LocalDateTime agreedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "limit_application_id", nullable = false)
    private LimitApplication limitApplication;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "term_id", nullable = false)
    private Term term;

    @Builder
    public ApplicationConsent(
            LocalDateTime agreedAt,
            LimitApplication limitApplication,
            Term term
    ) {
        this.agreedAt = agreedAt;
        this.limitApplication = limitApplication;
        this.term = term;
    }
}

