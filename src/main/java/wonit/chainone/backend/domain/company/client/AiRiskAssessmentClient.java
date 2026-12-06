package wonit.chainone.backend.domain.company.client;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClient.RequestHeadersSpec.ConvertibleClientHttpResponse;
import org.springframework.web.client.RestClientException;
import wonit.chainone.backend.global.config.AiServerProperties;

/** AI 서버에 기업 위험등급 평가를 요청합니다. */
@Component
public class AiRiskAssessmentClient {
    private final RestClient restClient;
    private final String path;

    public AiRiskAssessmentClient(@Qualifier("aiRestClient") RestClient restClient, AiServerProperties properties) {
        this.restClient = restClient;
        this.path = properties.riskAssessmentPath();
    }

    /**
     * 기업 한 곳의 위험등급을 평가합니다.
     *
     * @return AI 서버가 산출한 위험등급
     * @throws RiskAssessmentException 오류 응답, 형식이 맞지 않는 응답, 연결 실패나 타임아웃
     */
    public int assess(Long companyId) {
        RiskAssessmentResponse body;
        try {
            body = restClient.post()
                    .uri(path)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new RiskAssessmentRequest(companyId))
                    .exchange((request, response) -> {
                        int status = response.getStatusCode().value();
                        if (response.getStatusCode().isError()) {
                            String code = errorCode(response);
                            throw new RiskAssessmentException(status, code,
                                    "AI risk assessment failed: status=" + status + ", code=" + code);
                        }
                        return response.bodyTo(RiskAssessmentResponse.class);
                    });
        } catch (RestClientException exception) {
            throw new RiskAssessmentException("AI risk assessment request failed: " + exception.getMessage(),
                    exception);
        }

        if (body == null || !Boolean.TRUE.equals(body.isSuccess())
                || body.result() == null || body.result().alertCode() == null) {
            throw new RiskAssessmentException(200, body == null ? null : body.code(),
                    "AI risk assessment returned no alertCode");
        }
        return body.result().alertCode();
    }

    private static String errorCode(ConvertibleClientHttpResponse response) {
        try {
            RiskAssessmentResponse error = response.bodyTo(RiskAssessmentResponse.class);
            return error == null ? null : error.code();
        } catch (RuntimeException exception) {
            return null;
        }
    }
}
