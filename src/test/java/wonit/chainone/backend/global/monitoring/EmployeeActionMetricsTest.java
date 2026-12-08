package wonit.chainone.backend.global.monitoring;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.Metrics;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;

class EmployeeActionMetricsTest {
    private SimpleMeterRegistry registry;

    @BeforeEach
    void setUp() {
        registry = new SimpleMeterRegistry();
        Metrics.addRegistry(registry);
    }

    @AfterEach
    void tearDown() {
        Metrics.removeRegistry(registry);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void countsViewAndProcessSeparately() {
        double view = count("VIEW", "VIEW_EVALUATION", "SUCCESS");
        double approve = count("PROCESS", "APPROVE", "SUCCESS");
        double hold = count("PROCESS", "HOLD_LOAN", "CONFLICT");

        EmployeeActionMetrics.record(LogActionType.VIEW_EVALUATION, LogOutcome.SUCCESS);
        EmployeeActionMetrics.record(LogActionType.APPROVE, LogOutcome.SUCCESS);
        EmployeeActionMetrics.record(LogActionType.HOLD_LOAN, LogOutcome.CONFLICT);

        assertEquals(view + 1, count("VIEW", "VIEW_EVALUATION", "SUCCESS"));
        assertEquals(approve + 1, count("PROCESS", "APPROVE", "SUCCESS"));
        assertEquals(hold + 1, count("PROCESS", "HOLD_LOAN", "CONFLICT"));
    }

    @Test
    void ignoresNoticeAndMessageRead() {
        EmployeeActionMetrics.record(LogActionType.NOTICE, LogOutcome.SUCCESS);
        EmployeeActionMetrics.record(LogActionType.READ_MESSAGE, LogOutcome.SUCCESS);

        assertNull(registry.find(EmployeeActionMetrics.NAME).tag("action", "NOTICE").counter());
        assertNull(registry.find(EmployeeActionMetrics.NAME).tag("action", "READ_MESSAGE").counter());
    }

    @Test
    void countsOnlyAfterCommitInsideTransaction() {
        double before = count("PROCESS", "REJECT", "SUCCESS");
        TransactionSynchronizationManager.initSynchronization();
        EmployeeActionMetrics.record(LogActionType.REJECT, LogOutcome.SUCCESS);
        assertEquals(before, count("PROCESS", "REJECT", "SUCCESS"));

        TransactionSynchronizationManager.getSynchronizations().forEach(TransactionSynchronization::afterCommit);

        assertEquals(before + 1, count("PROCESS", "REJECT", "SUCCESS"));
    }

    private double count(String category, String action, String outcome) {
        Counter counter = registry.find(EmployeeActionMetrics.NAME)
                .tags("category", category, "action", action, "outcome", outcome)
                .counter();
        return counter == null ? 0 : counter.count();
    }
}
