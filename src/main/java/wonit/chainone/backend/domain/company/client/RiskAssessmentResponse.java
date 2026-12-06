package wonit.chainone.backend.domain.company.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

/** AI 서버 공통 응답 형식(isSuccess, code, message, result)을 받습니다. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RiskAssessmentResponse(
        @JsonProperty("isSuccess") Boolean isSuccess,
        String code,
        String message,
        Result result
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Result(Integer alertCode) {
    }
}
