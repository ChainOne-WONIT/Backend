package wonit.chainone.backend.domain.company.batch;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import wonit.chainone.backend.domain.company.client.AiRiskAssessmentClient;
import wonit.chainone.backend.domain.company.client.RiskAssessmentException;

@ExtendWith(MockitoExtension.class)
class CompanyRiskAssessmentProcessorTest {
    @Mock AiRiskAssessmentClient aiClient;

    CompanyRiskAssessmentProcessor processor;

    @BeforeEach
    void setUp() {
        processor = new CompanyRiskAssessmentProcessor(aiClient);
    }

    @Test
    void returnsResultWhenAssessmentSucceeds() {
        when(aiClient.assess(12L)).thenReturn(2);

        assertEquals(new RiskAssessmentResult(12L, 2), processor.process(12L));
    }

    @Test
    void filtersCompanyWhenOnlyThisCompanyFails() {
        when(aiClient.assess(12L)).thenThrow(new RiskAssessmentException(422, "AI_INPUT_DATA_MISSING", "missing"));

        assertNull(processor.process(12L));
    }

    @Test
    void filtersCompanyOnTimeout() {
        when(aiClient.assess(12L)).thenThrow(new RiskAssessmentException("timeout", new RuntimeException()));

        assertNull(processor.process(12L));
    }

    @Test
    void rethrowsWhenModelIsNotReady() {
        when(aiClient.assess(12L)).thenThrow(new RiskAssessmentException(503, "AI_MODEL_NOT_READY", "not ready"));

        assertThrows(RiskAssessmentException.class, () -> processor.process(12L));
    }
}
