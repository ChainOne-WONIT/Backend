package wonit.chainone.backend.domain.company.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.batch.core.BatchStatus;
import org.springframework.batch.core.job.Job;
import org.springframework.batch.core.job.JobExecution;
import org.springframework.batch.core.job.parameters.JobParametersBuilder;
import org.springframework.batch.core.launch.JobOperator;
import org.springframework.batch.core.step.StepExecution;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import wonit.chainone.backend.domain.company.client.AiRiskAssessmentClient;
import wonit.chainone.backend.domain.company.client.RiskAssessmentException;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;

/** Reader → Processor → Writer가 실제 Job으로 묶여 돌 때의 동작을 확인합니다. AI 서버만 가짜로 바꿉니다. */
@SpringBootTest(properties = {
        "app.datasource.rds.url=jdbc:h2:mem:rds-risk-job;MODE=MySQL",
        "app.datasource.rds.username=sa",
        "app.datasource.rds.password=",
        "app.datasource.rds.driver-class-name=org.h2.Driver",
        "app.datasource.trade.url=jdbc:h2:mem:trade-risk-job;MODE=MySQL",
        "app.datasource.trade.username=sa",
        "app.datasource.trade.password=",
        "app.datasource.trade.driver-class-name=org.h2.Driver",
        "auth.jwt.secret=a-32-byte-or-longer-test-secret-value"
})
class CompanyRiskAssessmentJobTest {
    @Autowired JobOperator jobOperator;
    @Autowired @Qualifier("companyRiskAssessmentJob") Job job;
    @Autowired CompanyRepository companyRepository;
    @MockitoBean AiRiskAssessmentClient aiClient;

    @AfterEach
    void tearDown() {
        companyRepository.deleteAll();
    }

    @Test
    void updatesAssessedCompaniesAndKeepsValueOfFailedOne() throws Exception {
        Long first = company("100", CompanyStatus.APPROVED);
        Long failed = company("200", CompanyStatus.APPROVED);
        Long pending = company("300", CompanyStatus.PENDING);
        Long third = company("400", CompanyStatus.APPROVED);
        when(aiClient.assess(first)).thenReturn(1);
        when(aiClient.assess(failed)).thenThrow(new RiskAssessmentException(422, "AI_INPUT_DATA_MISSING", "missing"));
        when(aiClient.assess(third)).thenReturn(3);

        JobExecution execution = run();

        assertEquals(BatchStatus.COMPLETED, execution.getStatus());
        StepExecution step = execution.getStepExecutions().iterator().next();
        assertEquals(3, step.getReadCount());
        assertEquals(2, step.getWriteCount());
        assertEquals(1, step.getFilterCount());
        assertEquals("1", alertCode(first));
        assertEquals("0", alertCode(failed));
        assertEquals("0", alertCode(pending));
        assertEquals("3", alertCode(third));
        verify(aiClient, never()).assess(pending);
    }

    @Test
    void failsJobAndKeepsValuesWhenModelIsNotReady() throws Exception {
        Long first = company("100", CompanyStatus.APPROVED);
        Long second = company("200", CompanyStatus.APPROVED);
        when(aiClient.assess(first)).thenReturn(2);
        when(aiClient.assess(second)).thenThrow(new RiskAssessmentException(503, "AI_MODEL_NOT_READY", "not ready"));

        JobExecution execution = run();

        assertEquals(BatchStatus.FAILED, execution.getStatus());
        // 같은 chunk 안에서 실패했으므로 chunk 전체가 롤백되어 앞 기업도 기존 값이 남습니다.
        assertEquals("0", alertCode(first));
        assertEquals("0", alertCode(second));
    }

    private JobExecution run() throws Exception {
        return jobOperator.start(job, new JobParametersBuilder()
                .addLocalDateTime("requestedAt", LocalDateTime.now())
                .addLong("nonce", System.nanoTime())
                .toJobParameters());
    }

    private Long company(String number, CompanyStatus status) {
        return companyRepository.save(Company.builder().businessNumber(number).loginId("login" + number)
                .password("pw").companyName("기업" + number).status(status).alertCode("0").build()).getId();
    }

    private String alertCode(Long companyId) {
        return companyRepository.findById(companyId).orElseThrow().getAlertCode();
    }
}
