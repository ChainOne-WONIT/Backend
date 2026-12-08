package wonit.chainone.backend.domain.company.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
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
import wonit.chainone.backend.domain.company.repository.AlertRepository;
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
    @Autowired AlertRepository alertRepository;
    @MockitoBean AiRiskAssessmentClient aiClient;

    @AfterEach
    void tearDown() {
        alertRepository.deleteAll();
        companyRepository.deleteAll();
    }

    @Test
    void savesRoundedScoreAndKeepsValueOfFailedOne() throws Exception {
        Long first = company("100", CompanyStatus.APPROVED, "005930");
        Long failed = company("200", CompanyStatus.APPROVED, "000660");
        Long pending = company("300", CompanyStatus.PENDING, "035720");
        Long unlisted = company("400", CompanyStatus.APPROVED, null);
        Long third = company("500", CompanyStatus.APPROVED, "000270");
        when(aiClient.assess(first, "005930")).thenReturn(new BigDecimal("42.10"));
        when(aiClient.assess(failed, "000660"))
                .thenThrow(new RiskAssessmentException(422, "AI_INPUT_DATA_MISSING", "missing"));
        when(aiClient.assess(third, "000270")).thenReturn(new BigDecimal("61.5"));

        JobExecution execution = run();

        assertEquals(BatchStatus.COMPLETED, execution.getStatus());
        StepExecution step = execution.getStepExecutions().iterator().next();
        assertEquals(3, step.getReadCount());
        assertEquals(2, step.getWriteCount());
        assertEquals(1, step.getFilterCount());
        assertEquals(42, alertCode(first));  // 42.10 → 42
        assertNull(alertCode(failed));       // 실패 → 기존 값 유지
        assertNull(alertCode(pending));      // 승인 전 → 대상 아님
        assertNull(alertCode(unlisted));     // 종목코드 없음 → 대상 아님
        assertEquals(62, alertCode(third));  // 61.5 → 62
        // 주의 기준(40점) 이상인 두 기업에 경보가 생깁니다.
        assertEquals(2, alertRepository.count());
        verify(aiClient, never()).assess(eq(pending), any());
        verify(aiClient, never()).assess(eq(unlisted), any());
        // 종목코드가 없어 빠진 승인 기업 수가 실행 이력에 남습니다.
        assertEquals(1L, execution.getExecutionContext().getLong(MissingStockCodeListener.MISSING_STOCK_CODE_COUNT));
    }

    @Test
    void failsJobWhenResponseDoesNotMatchContract() throws Exception {
        Long first = company("100", CompanyStatus.APPROVED, "005930");
        when(aiClient.assess(first, "005930"))
                .thenThrow(RiskAssessmentException.contractViolation(200, "COMMON2000", "riskScore missing"));

        JobExecution execution = run();

        // 기업별로 건너뛰면 아무것도 갱신되지 않은 채 COMPLETED로 끝나므로, 규격 불일치는 Job을 실패시킵니다.
        assertEquals(BatchStatus.FAILED, execution.getStatus());
        assertNull(alertCode(first));
    }

    @Test
    void failsJobAndKeepsValuesWhenModelIsNotReady() throws Exception {
        Long first = company("100", CompanyStatus.APPROVED, "005930");
        Long second = company("200", CompanyStatus.APPROVED, "000660");
        when(aiClient.assess(first, "005930")).thenReturn(new BigDecimal("55"));
        when(aiClient.assess(second, "000660"))
                .thenThrow(new RiskAssessmentException(503, "AI_MODEL_NOT_READY", "not ready"));

        JobExecution execution = run();

        assertEquals(BatchStatus.FAILED, execution.getStatus());
        // 같은 chunk 안에서 실패했으므로 chunk 전체가 롤백되어 앞 기업도 기존 값이 남습니다.
        assertNull(alertCode(first));
        assertNull(alertCode(second));
        assertEquals(0, alertRepository.count());
    }

    private JobExecution run() throws Exception {
        return jobOperator.start(job, new JobParametersBuilder()
                .addLocalDateTime("requestedAt", LocalDateTime.now())
                .addLong("nonce", System.nanoTime())
                .toJobParameters());
    }

    private Long company(String number, CompanyStatus status, String stockCode) {
        return companyRepository.save(Company.builder().businessNumber(number).loginId("login" + number)
                .password("pw").companyName("기업" + number).status(status).stockCode(stockCode)
                .build()).getId();
    }

    private Integer alertCode(Long companyId) {
        return companyRepository.findById(companyId).orElseThrow().getAlertCode();
    }
}
