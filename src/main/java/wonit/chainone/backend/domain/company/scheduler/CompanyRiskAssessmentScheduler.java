package wonit.chainone.backend.domain.company.scheduler;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParameters;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import wonit.chainone.backend.domain.company.batch.MissingStockCodeListener;

/**
 * 정해진 시간에 기업 위험등급 재평가 Job(companyRiskAssessmentJob)을 실행합니다.
 * 여러 Pod에서 동시에 돌지 않도록 한 인스턴스에서만 ai.risk-assessment.enabled=true로 켭니다.
 */
@Slf4j
@Component
@ConditionalOnProperty(name = "ai.risk-assessment.enabled", havingValue = "true")
public class CompanyRiskAssessmentScheduler {
    static final String REQUESTED_AT = "requestedAt";

    private final JobOperator jobOperator;
    private final Job companyRiskAssessmentJob;
    private final Clock clock;

    public CompanyRiskAssessmentScheduler(JobOperator jobOperator,
                                          @Qualifier("companyRiskAssessmentJob") Job companyRiskAssessmentJob,
                                          Clock clock) {
        this.jobOperator = jobOperator;
        this.companyRiskAssessmentJob = companyRiskAssessmentJob;
        this.clock = clock;
    }

    @Scheduled(cron = "${ai.risk-assessment.cron:0 0 3 * * *}", zone = "Asia/Seoul")
    public void runJob() {
        // 같은 파라미터로는 이미 끝난 Job을 다시 실행할 수 없으므로, 실행 시각을 넣어 회차마다 새 JobInstance를 만듭니다.
        JobParameters parameters = new JobParametersBuilder()
                .addLocalDateTime(REQUESTED_AT, LocalDateTime.now(clock))
                .toJobParameters();
        try {
            JobExecution execution = jobOperator.start(companyRiskAssessmentJob, parameters);
            log.info("Risk assessment job finished: status={}, excludedWithoutStockCode={}", execution.getStatus(),
                    execution.getExecutionContext().getLong(MissingStockCodeListener.MISSING_STOCK_CODE_COUNT, 0L));
            for (StepExecution step : execution.getStepExecutions()) {
                log.info("{}: read={}, updated={}, skipped={}, exitStatus={}", step.getStepName(),
                        step.getReadCount(), step.getWriteCount(), step.getFilterCount(),
                        step.getExitStatus().getExitCode());
            }
        } catch (Exception exception) {
            log.error("Risk assessment job could not start", exception);
        }
    }
}
