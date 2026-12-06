package wonit.chainone.backend.domain.term.entity;

import jakarta.persistence.*;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "term")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Term extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "term_id")
    private Long id;

    @Column(name = "term_type", nullable = false)
    private String termType;

    @Column(name = "version", nullable = false)
    private String version;

    @Column(name = "term_url")
    private String termUrl;

    @Column(name = "term_title", nullable = false)
    private String termTitle;

    @Column(name = "is_active", nullable = false)
    private Boolean active;

    @Column(name = "is_required")
    private Boolean required;

    @Builder
    public Term(
            String termType,
            String version,
            String termUrl,
            String termTitle,
            Boolean active,
            Boolean required
    ) {
        this.termType = termType;
        this.version = version;
        this.termUrl = termUrl;
        this.termTitle = termTitle;
        this.active = active;
        this.required = required;
    }

    public boolean isRequiredForSignup() {
        return !Boolean.FALSE.equals(required);
    }
}

