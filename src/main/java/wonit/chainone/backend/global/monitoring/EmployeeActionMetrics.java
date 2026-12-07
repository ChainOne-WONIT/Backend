package wonit.chainone.backend.global.monitoring;

import io.micrometer.core.instrument.Metrics;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;

/**
 * 직원의 조회·처리 기록(log 테이블)을 Prometheus 지표로도 셉니다.
 * Grafana에서 chainone_employee_actions_total{category, action, outcome}로 봅니다.
 *
 * <p>공지(NOTICE)와 알림 읽음(READ_MESSAGE)은 조회·처리가 아니어서 세지 않습니다.
 * 트랜잭션 안에서 불리면 커밋된 뒤에만 세서, 롤백된 기록은 지표에 남지 않습니다.
 */
public final class EmployeeActionMetrics {
    public static final String NAME = "chainone.employee.actions";

    private EmployeeActionMetrics() {
    }

    public static void record(LogActionType actionType, LogOutcome outcome) {
        if (actionType == null || actionType == LogActionType.NOTICE || actionType == LogActionType.READ_MESSAGE) {
            return;
        }
        Runnable increment = () -> Metrics.counter(NAME,
                "category", actionType == LogActionType.VIEW_EVALUATION ? "VIEW" : "PROCESS",
                "action", actionType.name(),
                "outcome", outcome == null ? "UNKNOWN" : outcome.name()).increment();
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    increment.run();
                }
            });
        } else {
            increment.run();
        }
    }
}
