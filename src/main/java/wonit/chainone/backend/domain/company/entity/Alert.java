package wonit.chainone.backend.domain.company.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.global.common.BaseEntity;

@Getter
@Entity
@Table(name = "alert")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Alert extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id")
    private Long id;

    @Column(name = "end_at")
    private LocalDateTime endAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "company_id", nullable = false)
    private Company company;

    @Column(name = "total_score", precision = 19, scale = 2)
    private BigDecimal totalScore;

    @Column(name = "reasons")
    private String reasons;

    @Builder
    public Alert(
            LocalDateTime endAt,
            Company company,
            BigDecimal totalScore,
            String reasons
    ) {
        this.endAt = endAt;
        this.company = company;
        this.totalScore = totalScore;
        this.reasons = reasons;
    }

    public boolean isActive(LocalDateTime now) {
        return endAt == null || endAt.isAfter(now);
    }

    /** AI 위험평가 배치가 새 점수로 바꾼다. 근거는 그대로 둔다 */
    public void changeScore(BigDecimal newScore) {
        this.totalScore = newScore;
    }

    /** 경보를 해제한다. 이 시각부터 진행 중인 경보가 아니다 */
    public void end(LocalDateTime endedAt) {
        this.endAt = endedAt;
    }

    // 이벤트 신호 등을 경보 점수에 반영한다. 점수는 newScore로 바꾸고 사유는 줄을 바꿔 덧붙인다
    public void applySignal(BigDecimal newScore, String reason) {
        this.totalScore = newScore;
        this.reasons = reasons == null || reasons.isBlank() ? reason : reasons + "\n" + reason;
    }
}

