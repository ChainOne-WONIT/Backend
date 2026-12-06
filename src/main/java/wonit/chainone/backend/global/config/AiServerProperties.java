package wonit.chainone.backend.global.config;

import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * AI 서버 접속 설정. 주소와 토큰은 환경변수로 받습니다.
 *
 * @param baseUrl AI 서버 Base URL
 * @param token 서비스 토큰. 비어 있으면 Authorization 헤더를 보내지 않습니다.
 * @param riskAssessmentPath 위험등급 평가 API 경로
 * @param connectTimeout 연결 타임아웃
 * @param readTimeout 응답 대기 타임아웃
 */
@ConfigurationProperties(prefix = "ai.server")
public record AiServerProperties(
        String baseUrl,
        String token,
        String riskAssessmentPath,
        Duration connectTimeout,
        Duration readTimeout
) {
    public AiServerProperties {
        baseUrl = baseUrl == null ? "" : baseUrl;
        token = token == null ? "" : token;
        riskAssessmentPath = riskAssessmentPath == null || riskAssessmentPath.isBlank()
                ? "/api/v1/risk-assessments" : riskAssessmentPath;
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(3) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(30) : readTimeout;
    }
}
