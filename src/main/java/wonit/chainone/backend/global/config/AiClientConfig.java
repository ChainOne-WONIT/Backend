package wonit.chainone.backend.global.config;

import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

@Configuration(proxyBeanMethods = false)
@EnableConfigurationProperties(AiServerProperties.class)
public class AiClientConfig {

    @Bean
    RestClient aiRestClient(AiServerProperties properties) {
        return configure(RestClient.builder(), properties).build();
    }

    /** 테스트에서 MockRestServiceServer를 붙인 builder에도 같은 설정을 적용하려고 분리했습니다. */
    public static RestClient.Builder configure(RestClient.Builder builder, AiServerProperties properties) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(properties.connectTimeout());
        requestFactory.setReadTimeout(properties.readTimeout());
        builder.requestFactory(requestFactory)
                .baseUrl(properties.baseUrl())
                .bufferContent((uri, method) -> HttpMethod.POST.equals(method)
                        && properties.riskAssessmentPath().equals(uri.getPath()));
        if (!properties.token().isBlank()) {
            builder.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.token());
        }
        return builder;
    }
}
