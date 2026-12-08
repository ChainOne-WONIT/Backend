package wonit.chainone.backend.domain.company.batch;

import org.springframework.batch.core.configuration.annotation.StepScope;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.builder.JobBuilder;
import org.springframework.batch.core.repository.JobRepository;
import org.springframework.batch.core.step.Step;
import org.springframework.batch.core.step.builder.StepBuilder;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.transaction.PlatformTransactionManager;
import wonit.chainone.backend.domain.company.client.AiRiskAssessmentClient;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;

/**
 * 기업 위험등급 재평가 Job.
 * <pre>
 * companyRiskAssessmentJob
 *   └─ companyRiskAssessmentStep (chunk = 10)
 *        Reader    종목코드가 있는 승인 기업(id, 종목코드)을 100개씩 읽기
 *        Processor 기업마다 AI 서버에 평가 요청 → riskScore → 0~100 정수 점수
 *        Writer    company.alert_code를 점수로 갱신하고, 주의 기준(40점)을 넘나들 때 경보를 만들거나 해제
 * </pre>
 */
@Configuration(proxyBeanMethods = false)
public class CompanyRiskAssessmentJobConfig {
    public static final String JOB_NAME = "companyRiskAssessmentJob";
    static final String STEP_NAME = "companyRiskAssessmentStep";
    /**
     * 승인된 기업 중 종목코드가 있는 기업만 평가합니다.
     * 가입 심사 중이거나 반려된 기업은 거래가 없어 평가 지표가 없고,
     * 종목코드가 없는 기업은 AI 서버가 찾을 수 없습니다(제외 건수는 MissingStockCodeListener가 기록).
     */
    static final CompanyStatus TARGET_STATUS = CompanyStatus.APPROVED;
    static final int READ_PAGE_SIZE = 100;
    /**
     * 한 트랜잭션에서 처리할 기업 수.
     * AI 호출이 chunk 트랜잭션 안에서 일어나므로, 너무 크게 잡으면 DB 커넥션을 오래 붙잡습니다.
     */
    static final int CHUNK_SIZE = 10;

    @Bean
    Job companyRiskAssessmentJob(JobRepository jobRepository, Step companyRiskAssessmentStep,
                                 CompanyRepository companyRepository) {
        return new JobBuilder(JOB_NAME, jobRepository)
                .listener(new MissingStockCodeListener(companyRepository, TARGET_STATUS))
                .start(companyRiskAssessmentStep)
                .build();
    }

    @Bean
    Step companyRiskAssessmentStep(JobRepository jobRepository,
                                   @Qualifier("rdsTransactionManager") PlatformTransactionManager transactionManager,
                                   CompanyIdItemReader companyIdItemReader,
                                   AiRiskAssessmentClient aiClient,
                                   CompanyRepository companyRepository,
                                   AlertRepository alertRepository) {
        return new StepBuilder(STEP_NAME, jobRepository)
                .<RiskAssessmentTarget, RiskAssessmentResult>chunk(CHUNK_SIZE)
                .transactionManager(transactionManager)
                .reader(companyIdItemReader)
                .processor(new CompanyRiskAssessmentProcessor(aiClient))
                .writer(new CompanyAlertCodeWriter(companyRepository, alertRepository))
                .build();
    }

    /** Reader는 읽은 위치를 기억하므로 Step을 실행할 때마다 새로 만듭니다. */
    @Bean
    @StepScope
    CompanyIdItemReader companyIdItemReader(CompanyRepository companyRepository) {
        return new CompanyIdItemReader(companyRepository, TARGET_STATUS, READ_PAGE_SIZE);
    }
}
