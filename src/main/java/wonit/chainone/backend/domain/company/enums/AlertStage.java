package wonit.chainone.backend.domain.company.enums;

import java.math.BigDecimal;
import lombok.Getter;
import lombok.RequiredArgsConstructor;

/**
 * 경보 단계. 기준 점수는 노션 명세(운영 설정값)의 관심 40 · 주의 50 · 경보 60점이다.
 * 설정값 API가 생기면 기준 점수를 그쪽에서 받도록 바꾼다.
 */
@Getter
@RequiredArgsConstructor
public enum AlertStage {
    NORMAL("정상", BigDecimal.ZERO),
    WATCH("관심", new BigDecimal("40")),
    CAUTION("주의", new BigDecimal("50")),
    ALERT("경보", new BigDecimal("60"));

    private final String label;
    private final BigDecimal minimumScore;

    public static AlertStage of(BigDecimal score) {
        if (score == null) {
            return NORMAL;
        }
        AlertStage result = NORMAL;
        for (AlertStage stage : values()) {
            if (score.compareTo(stage.minimumScore) >= 0) {
                result = stage;
            }
        }
        return result;
    }
}
