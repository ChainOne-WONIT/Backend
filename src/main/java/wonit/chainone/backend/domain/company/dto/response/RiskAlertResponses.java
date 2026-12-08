package wonit.chainone.backend.domain.company.dto.response;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;

/** 여신 리스크 경보 목록·상세 응답 */
public final class RiskAlertResponses {
    private RiskAlertResponses() {
    }

    /** kind: payDelay · repayDelay · orderDrop · deliveryDelay · event */
    public record Signal(String kind, String label, String detail, int points) {
    }

    public record Action(String type, String by, LocalDateTime at) {
    }

    /** 경보 기업에 기대고 있는(그 기업에서 납품받는) 위쪽 기업 */
    public record Propagation(
            Long companyId,
            String name,
            int distance,
            /** 의존도 (%) — 그 기업의 매입 중 아래 기업에서 받은 비중 */
            int dependency,
            /** 그 기업이 받은 실행 중 대출 잔액 */
            BigDecimal exposure,
            GradeStatus grade,
            /** 위험도 0~100 */
            int risk
    ) {
    }

    public record RiskAlert(
            Long alertId,
            Long companyId,
            String companyName,
            /** 예: 3차 협력사, 원청 */
            String tier,
            String industry,
            List<Signal> signals,
            int score,
            /** 주의 / 위험 */
            String stage,
            /** 부도·회생 신청·휴폐업 이벤트로 바로 경보가 된 경우 그 근거 */
            String immediate,
            List<Action> actions,
            List<Propagation> propagation,
            LocalDateTime createdAt,
            LocalDateTime endAt
    ) {
    }

    /** 단계 기준 점수: 주의 이상이면 경보, 위험 이상이면 위험 단계 */
    public record Stages(int caution, int danger) {
    }

    public record Weights(int payDelay, int repayDelay, int orderDrop, int deliveryDelay, int event) {
    }

    public record Stats(long alertCompanies, long danger, long newSignalsThisWeek, long actionsDone) {
    }

    public record RiskAlertList(Stats stats, Stages stages, Weights weights, List<RiskAlert> alerts) {
    }

    public record RiskAlertDetail(RiskAlert alert, Stages stages, Weights weights) {
    }
}
