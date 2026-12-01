package wonit.chainone.backend.domain.credit.service;

import com.anthropic.client.AnthropicClient;
import com.anthropic.errors.AnthropicServiceException;
import com.anthropic.models.messages.MessageCreateParams;
import com.anthropic.models.messages.StopReason;
import com.anthropic.models.messages.StructuredMessage;
import com.anthropic.models.messages.StructuredMessageCreateParams;
import com.anthropic.core.JsonValue;
import com.fasterxml.jackson.annotation.JsonPropertyDescription;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import tools.jackson.databind.json.JsonMapper;
import wonit.chainone.backend.domain.credit.model.RiskFactor;

/**
 * 규칙으로 뽑은 평가 근거를 Claude로 기업 담당자가 읽기 쉬운 문장으로 다듬는다.
 * Claude는 판정에 관여하지 않으며, 문장이 검증을 통과하지 못하거나 호출이 실패하면 템플릿 문장을 쓴다.
 */
@Slf4j
@Component
public class CreditRiskExplanationGenerator {
    static final int MAX_MESSAGE_LENGTH = 120;
    private static final Pattern NUMBER = Pattern.compile("\\d+(?:\\.\\d+)?");
    // 판정·대출 결과를 언급하는 문장은 받지 않는다. 등급은 화면의 다른 영역이 보여준다.
    private static final List<String> FORBIDDEN_WORDS = List.of("부실확률", "등급", "승인", "거절", "한도");

    private static final String SYSTEM_PROMPT = """
            당신은 은행의 기업 고객 화면에 들어갈 신용위험 평가 근거 문장을 다듬는 역할입니다.
            입력은 규칙으로 계산된 평가 근거 목록(JSON)이며, 각 항목에 code, type(NEGATIVE=위험 요인, POSITIVE=긍정 요인), sentence가 있습니다.

            각 항목마다 sentence의 사실을 그대로 유지하면서, 중소기업 대표나 재무 담당자가 한눈에 이해할 수 있는 한국어 문장 하나로 다듬어 주세요.
            - 존댓말(~습니다)로, 한 문장, 공백 포함 %d자 이내로 씁니다.
            - sentence에 있는 숫자는 그대로 쓰고, 새로운 숫자나 사실을 만들지 않습니다.
            - 위험 요인에는 원인을 짧게 덧붙여도 되지만, 부실확률·등급·대출 승인이나 거절·한도는 언급하지 않습니다.
            - 입력의 code를 그대로 돌려주고, 입력에 있는 모든 항목에 대해 하나씩 답합니다.
            """.formatted(MAX_MESSAGE_LENGTH);

    private final ObjectProvider<AnthropicClient> clientProvider;
    private final JsonMapper jsonMapper;
    private final String model;
    private final long maxTokens;

    public CreditRiskExplanationGenerator(
            ObjectProvider<AnthropicClient> clientProvider,
            JsonMapper jsonMapper,
            @Value("${ai.claude.model:claude-opus-5-5}") String model,
            @Value("${ai.claude.max-tokens:4000}") long maxTokens
    ) {
        this.clientProvider = clientProvider;
        this.jsonMapper = jsonMapper;
        this.model = model;
        this.maxTokens = maxTokens;
    }

    /** factors와 같은 순서로 화면에 보여줄 문장을 돌려준다. */
    public List<String> explain(List<RiskFactor> factors) {
        if (factors.isEmpty()) {
            return List.of();
        }
        AnthropicClient client = clientProvider.getIfAvailable();
        if (client == null) {
            return templates(factors);
        }
        Map<String, String> generated;
        try {
            generated = requestSentences(client, factors);
        } catch (AnthropicServiceException e) {
            log.warn("Claude 설명 생성 실패, 템플릿 사용: status={}", e.statusCode(), e);
            return templates(factors);
        } catch (RuntimeException e) {
            log.warn("Claude 설명 생성 실패, 템플릿 사용", e);
            return templates(factors);
        }
        return factors.stream()
                .map(factor -> {
                    String candidate = generated.get(factor.code());
                    return isAcceptable(factor, candidate) ? candidate.strip() : factor.templateMessage();
                })
                .toList();
    }

    private Map<String, String> requestSentences(AnthropicClient client, List<RiskFactor> factors) {
        List<Map<String, String>> input = factors.stream()
                .map(factor -> Map.of(
                        "code", factor.code(),
                        "type", factor.type().name(),
                        "sentence", factor.templateMessage()))
                .toList();

        StructuredMessageCreateParams<ExplanationResult> params = MessageCreateParams.builder()
                .model(model)
                .maxTokens(maxTokens)
                .system(SYSTEM_PROMPT)
                .outputConfig(ExplanationResult.class)
                .addUserMessage(jsonMapper.writeValueAsString(input))
                // 안전 분류기가 요청을 거절하면 서버에서 다른 모델로 다시 시도한다.
                .putAdditionalHeader("anthropic-beta", "server-side-fallback-2026-07-01")
                .putAdditionalBodyProperty("fallbacks", JsonValue.from("default"))
                .build();

        StructuredMessage<ExplanationResult> response = client.messages().create(params);
        if (response.stopReason().filter(reason -> reason.equals(StopReason.END_TURN)).isEmpty()) {
            log.warn("Claude 응답이 정상 종료되지 않음, 템플릿 사용: stopReason={}", response.stopReason());
            return Map.of();
        }
        Map<String, String> sentences = new HashMap<>();
        response.content().stream()
                .flatMap(block -> block.text().stream())
                .map(text -> text.text())
                .filter(result -> result != null && result.items() != null)
                .flatMap(result -> result.items().stream())
                .filter(item -> item != null && item.code() != null)
                .forEach(item -> sentences.putIfAbsent(item.code(), item.message()));
        return sentences;
    }

    /**
     * LLM 문장이 화면에 써도 되는지 검사한다.
     * 템플릿에 없는 숫자, 판정 관련 단어, 너무 긴 문장, 줄바꿈이 있으면 거부한다.
     */
    static boolean isAcceptable(RiskFactor factor, String candidate) {
        if (candidate == null || candidate.isBlank()) {
            return false;
        }
        String text = candidate.strip();
        if (text.length() > MAX_MESSAGE_LENGTH || text.contains("\n")) {
            return false;
        }
        for (String word : FORBIDDEN_WORDS) {
            if (text.contains(word) && !factor.templateMessage().contains(word)) {
                return false;
            }
        }
        Set<String> allowedNumbers = numbers(factor.templateMessage());
        return allowedNumbers.containsAll(numbers(text));
    }

    private static Set<String> numbers(String text) {
        Set<String> result = new HashSet<>();
        Matcher matcher = NUMBER.matcher(text.replace(",", ""));
        while (matcher.find()) {
            result.add(matcher.group());
        }
        return result;
    }

    private static List<String> templates(List<RiskFactor> factors) {
        return factors.stream().map(RiskFactor::templateMessage).toList();
    }

    record ExplanationResult(
            @JsonPropertyDescription("입력 항목마다 하나씩, 입력과 같은 순서로")
            List<ExplanationItem> items
    ) {
    }

    record ExplanationItem(
            @JsonPropertyDescription("입력 항목의 code를 그대로")
            String code,
            @JsonPropertyDescription("다듬은 한국어 문장 한 개")
            String message
    ) {
    }
}
