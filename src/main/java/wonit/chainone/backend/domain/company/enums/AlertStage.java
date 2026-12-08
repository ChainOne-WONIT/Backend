package wonit.chainone.backend.domain.company.enums;

import java.math.BigDecimal;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;

/**
 * 위험 단계. AI 위험평가 점수(company.alert_code, 0~100)와 경보 점수(alert.total_score)를 같은 기준으로 나눈다:
 * 안정 0~39 · 주의 40~69 · 위험 70~100. 경보는 주의 기준(40점) 이상일 때 생긴다.
 * 신용위험 등급(GradeStatus)도 이 단계로 정한다. 설정값 API가 생기면 기준 점수를 그쪽에서 받도록 바꾼다.
 */
@Getter
@RequiredArgsConstructor
public enum AlertStage {
    STABLE("안정", BigDecimal.ZERO, GradeStatus.STABLE),
    CAUTION("주의", new BigDecimal("40"), GradeStatus.WATCH),
    DANGER("위험", new BigDecimal("70"), GradeStatus.EXCLUDED);

    private final String label;
    private final BigDecimal minimumScore;
    /** 같은 점수 구간의 신용위험 등급 */
    private final GradeStatus gradeStatus;

    public static AlertStage of(BigDecimal score) {
        if (score == null) {
            return STABLE;
        }
        AlertStage result = STABLE;
        for (AlertStage stage : values()) {
            if (score.compareTo(stage.minimumScore) >= 0) {
                result = stage;
            }
        }
        return result;
    }

    public static AlertStage of(Integer score) {
        return of(score == null ? null : BigDecimal.valueOf(score));
    }

    /** 경보를 띄울 점수인지 (주의 기준 이상) */
    public static boolean isAlert(BigDecimal score) {
        return of(score) != STABLE;
    }

    /** AI 위험평가 점수(alert_code)로 정한 신용위험 등급. 아직 평가 전(null)이면 null */
    public static GradeStatus gradeOf(Integer score) {
        return score == null ? null : of(score).gradeStatus;
    }
}
