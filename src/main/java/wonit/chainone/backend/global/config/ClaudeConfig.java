package wonit.chainone.backend.global.config;

import com.anthropic.client.AnthropicClient;
import com.anthropic.client.okhttp.AnthropicOkHttpClient;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnExpression;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ClaudeConfig {

    // API 키가 없으면 빈을 만들지 않는다. 이 경우 설명 문장은 템플릿으로 채운다.
    @Bean
    @ConditionalOnExpression("!'${ai.claude.api-key:}'.isBlank()")
    AnthropicClient anthropicClient(@Value("${ai.claude.api-key}") String apiKey) {
        return AnthropicOkHttpClient.builder()
                .apiKey(apiKey)
                .build();
    }
}
