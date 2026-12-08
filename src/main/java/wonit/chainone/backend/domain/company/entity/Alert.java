package wonit.chainone.backend.domain.company.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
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

    /** AI 위험평가 근거 줄의 머리말. 예: "AI 위험 평가 73점" */
    public static final String AI_REASON_PREFIX = "AI 위험 평가 ";

    /** AI 위험평가 점수를 근거 한 줄로 쓴다 */
    public static String aiReason(int score) {
        return AI_REASON_PREFIX + score + "점";
    }

    public static boolean isAiReason(String line) {
        return line.trim().startsWith(AI_REASON_PREFIX);
    }

    /**
     * AI 위험평가 배치가 새 점수로 바꾼다. 근거의 AI 점수 줄도 새 점수로 바꾸고(없으면 덧붙인다),
     * 이벤트 등 다른 근거는 그대로 둔다.
     */
    public void changeAiScore(int score) {
        this.totalScore = BigDecimal.valueOf(score);
        String line = aiReason(score);
        if (reasons == null || reasons.isBlank()) {
            this.reasons = line;
            return;
        }
        List<String> lines = new ArrayList<>();
        boolean found = false;
        for (String existing : reasons.split("\\R")) {
            if (isAiReason(existing)) {
                found = true;
                lines.add(line);
            } else {
                lines.add(existing);
            }
        }
        if (!found) {
            lines.add(line);
        }
        this.reasons = String.join("\n", lines);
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

