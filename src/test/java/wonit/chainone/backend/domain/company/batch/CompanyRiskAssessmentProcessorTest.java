package wonit.chainone.backend.domain.company.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import wonit.chainone.backend.domain.company.client.AiRiskAssessmentClient;
import wonit.chainone.backend.domain.company.client.RiskAssessmentException;

@ExtendWith(MockitoExtension.class)
class CompanyRiskAssessmentProcessorTest {
    static final RiskAssessmentTarget TARGET = new RiskAssessmentTarget(12L, "005930");

    @Mock AiRiskAssessmentClient aiClient;

    CompanyRiskAssessmentProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new CompanyRiskAssessmentProcessor(aiClient);
    }

    @Test
    void roundsRiskScoreToInteger() {
        when(aiClient.assess(12L, "005930")).thenReturn(new BigDecimal("37.42"));

        RiskAssessmentResult result = processor.process(TARGET);

        assertEquals(new RiskAssessmentResult(12L, 37), result);
    }

    @Test
    void roundsHalfUpAtFirstDecimal() {
        when(aiClient.assess(12L, "005930")).thenReturn(new BigDecimal("39.5"));

        assertEquals(40, processor.process(TARGET).score());
    }

    @Test
    void clampsScoreToZeroToHundred() {
        assertEquals(100, RiskAssessmentResult.of(12L, new BigDecimal("130.2")).score());
        assertEquals(0, RiskAssessmentResult.of(12L, new BigDecimal("-3")).score());
    }

    @Test
    void skipsCompanyWithInvalidStockCodeWithoutCallingAi() {
        assertNull(processor.process(new RiskAssessmentTarget(12L, "5930")));
        assertNull(processor.process(new RiskAssessmentTarget(12L, "A05930")));

        verify(aiClient, never()).assess(anyLong(), any());
    }

    @Test
    void filtersCompanyWhenOnlyThisCompanyFails() {
        when(aiClient.assess(12L, "005930"))
                .thenThrow(new RiskAssessmentException(422, "AI_INPUT_DATA_MISSING", "missing"));

        assertNull(processor.process(TARGET));
    }

    @Test
    void filtersCompanyOnTimeout() {
        when(aiClient.assess(12L, "005930")).thenThrow(new RiskAssessmentException("timeout", new RuntimeException()));

        assertNull(processor.process(TARGET));
    }

    @Test
    void rethrowsWhenResponseDoesNotMatchContract() {
        when(aiClient.assess(12L, "005930"))
                .thenThrow(RiskAssessmentException.contractViolation(200, "COMMON2000", "riskScore missing"));

        assertThrows(RiskAssessmentException.class, () -> processor.process(TARGET));
    }

    @Test
    void rethrowsWhenModelIsNotReady() {
        when(aiClient.assess(12L, "005930"))
                .thenThrow(new RiskAssessmentException(503, "AI_MODEL_NOT_READY", "not ready"));

        assertThrows(RiskAssessmentException.class, () -> processor.process(TARGET));
    }
}
