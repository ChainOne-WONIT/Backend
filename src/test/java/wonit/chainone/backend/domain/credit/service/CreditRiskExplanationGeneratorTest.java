package wonit.chainone.backend.domain.credit.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.anthropic.client.AnthropicClient;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.domain.credit.enums.RiskFactorType;
import wonit.chainone.backend.domain.credit.model.RiskFactor;

class CreditRiskExplanationGeneratorTest {
    private static final RiskFactor DEBT = new RiskFactor(
            "DEBT_RATIO_INCREASED", RiskFactorType.NEGATIVE, "부채비율이 상승했습니다. (205% → 230%)");

    @SuppressWarnings("unchecked")
    private static CreditRiskExplanationGenerator generatorWith(AnthropicClient client) {
        ObjectProvider<AnthropicClient> provider = mock(ObjectProvider.class);
        when(provider.getIfAvailable()).thenReturn(client);
        return new CreditRiskExplanationGenerator(provider, JsonMapper.builder().build(), "claude-opus-5-5", 4000);
    }

    @Test
    void withoutApiKeyUsesTemplates() {
        CreditRiskExplanationGenerator generator = generatorWith(null);

        assertEquals(List.of(DEBT.templateMessage()), generator.explain(List.of(DEBT)));
    }

    @Test
    void emptyFactorsNeedNoCall() {
        AnthropicClient client = mock(AnthropicClient.class);

        assertEquals(List.of(), generatorWith(client).explain(List.of()));
    }

    @Test
    void clientFailureFallsBackToTemplates() {
        AnthropicClient client = mock(AnthropicClient.class);
        when(client.messages()).thenThrow(new IllegalStateException("network down"));

        assertEquals(List.of(DEBT.templateMessage()), generatorWith(client).explain(List.of(DEBT)));
    }

    @Test
    void acceptsRephrasingThatKeepsTheFacts() {
        assertTrue(CreditRiskExplanationGenerator.isAcceptable(DEBT,
                "부채비율이 205%에서 230%로 올라 재무 부담이 커졌습니다."));
    }

    @Test
    void rejectsInventedNumbers() {
        assertFalse(CreditRiskExplanationGenerator.isAcceptable(DEBT,
                "부채비율이 205%에서 240%로 올랐습니다."));
    }

    @Test
    void rejectsDecisionWords() {
        assertFalse(CreditRiskExplanationGenerator.isAcceptable(DEBT,
                "부채비율이 205%에서 230%로 올라 대출 한도가 줄 수 있습니다."));
    }

    @Test
    void rejectsBlankMultilineOrTooLongText() {
        assertFalse(CreditRiskExplanationGenerator.isAcceptable(DEBT, " "));
        assertFalse(CreditRiskExplanationGenerator.isAcceptable(DEBT, "부채비율이 올랐습니다.\n주의하세요."));
        assertFalse(CreditRiskExplanationGenerator.isAcceptable(DEBT,
                "가".repeat(CreditRiskExplanationGenerator.MAX_MESSAGE_LENGTH + 1)));
    }
}
