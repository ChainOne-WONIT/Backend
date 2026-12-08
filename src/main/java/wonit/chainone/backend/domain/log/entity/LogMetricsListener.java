package wonit.chainone.backend.domain.log.entity;

import jakarta.persistence.PostPersist;
import wonit.chainone.backend.global.monitoring.EmployeeActionMetrics;

/** log 행이 JPA로 저장될 때마다 모니터링 지표를 올립니다. */
public class LogMetricsListener {
    @PostPersist
    void afterInsert(Log log) {
        EmployeeActionMetrics.record(log.getActionType(), log.getOutcome());
    }
}
