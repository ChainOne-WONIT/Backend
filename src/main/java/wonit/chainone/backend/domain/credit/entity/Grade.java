package wonit.chainone.backend.domain.credit.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "grade")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Grade extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(name = "default_prob", precision = 10, scale = 6)
    private BigDecimal defaultProbability;

    @Enumerated(EnumType.STRING)
    @Column(name = "grade_status", nullable = false)
    private GradeStatus gradeStatus;

    @Column(name = "calculated_at", nullable = false)
    private LocalDateTime calculatedAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "trigger_type", nullable = false)
    private GradeTriggerType triggerType;

    // 평가 근거 목록(JSON 배열 [{type, message}]). ChainOne-AI의 chainone predict 결과를 그대로 저장한다.
    @Column(name = "explanation", columnDefinition = "TEXT")
    private String explanation;

    @Builder
    public Grade(
            Company company,
            BigDecimal defaultProbability,
            GradeStatus gradeStatus,
            LocalDateTime calculatedAt,
            GradeTriggerType triggerType,
            String explanation
    ) {
        this.company = company;
        this.defaultProbability = defaultProbability;
        this.gradeStatus = gradeStatus;
        this.calculatedAt = calculatedAt;
        this.triggerType = triggerType;
        this.explanation = explanation;
    }
}

