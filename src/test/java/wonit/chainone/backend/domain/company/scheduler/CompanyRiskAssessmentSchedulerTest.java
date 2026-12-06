package wonit.chainone.backend.domain.company.scheduler;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.launch.JobExecutionAlreadyRunningException;
import org.springframework.batch.core.launch.JobOperator;

@ExtendWith(MockitoExtension.class)
class CompanyRiskAssessmentSchedulerTest {
    static final ZoneId SEOUL = ZoneId.of("Asia/Seoul");
    static final Clock CLOCK = Clock.fixed(Instant.parse("2026-12-06T18:00:00Z"), SEOUL);

    @Mock JobOperator jobOperator;
    @Mock Job job;

    CompanyRiskAssessmentScheduler scheduler;

    @BeforeEach
    void setUp() {
        scheduler = new CompanyRiskAssessmentScheduler(jobOperator, job, CLOCK);
    }

    @Test
    void startsJobWithRunTimeAsParameter() throws Exception {
        scheduler.runJob();

        ArgumentCaptor<JobParameters> parameters = ArgumentCaptor.forClass(JobParameters.class);
        verify(jobOperator).start(eq(job), parameters.capture());
        assertEquals(LocalDateTime.of(2026, 12, 7, 3, 0),
                parameters.getValue().getLocalDateTime(CompanyRiskAssessmentScheduler.REQUESTED_AT));
    }

    @Test
    void doesNotPropagateWhenJobCannotStart() throws Exception {
        when(jobOperator.start(eq(job), any())).thenThrow(new JobExecutionAlreadyRunningException("running"));

        assertDoesNotThrow(scheduler::runJob);
    }
}
