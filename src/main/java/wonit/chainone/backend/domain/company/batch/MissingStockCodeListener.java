package wonit.chainone.backend.domain.company.batch;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.listener.JobExecutionListener;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;

/**
 * Job 시작 전에 종목코드가 없어 평가에서 빠지는 승인 기업 수를 셉니다.
 * AI 서버가 종목코드로 기업을 찾으므로 이 기업들은 평가할 수 없고 alert_code도 갱신되지 않습니다.
 * 조용히 빠지지 않도록 경고 로그를 남기고, Job 실행 이력(BATCH_JOB_EXECUTION_CONTEXT)에도 기록합니다.
 */
@Slf4j
@RequiredArgsConstructor
public class MissingStockCodeListener implements JobExecutionListener {
    public static final String MISSING_STOCK_CODE_COUNT = "missingStockCodeCount";

    private final CompanyRepository companyRepository;
    private final CompanyStatus targetStatus;

    @Override
    public void beforeJob(JobExecution jobExecution) {
        long missing = companyRepository.countWithoutStockCode(targetStatus);
        jobExecution.getExecutionContext().putLong(MISSING_STOCK_CODE_COUNT, missing);
        if (missing > 0) {
            log.warn("{} {} companies have no stockCode and are excluded from risk assessment",
                    missing, targetStatus);
        }
    }
}
