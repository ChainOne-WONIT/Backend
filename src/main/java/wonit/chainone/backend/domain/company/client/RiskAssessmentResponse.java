package wonit.chainone.backend.domain.company.client;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;
import java.math.BigDecimal;

/** AI 서버 공통 응답 형식(isSuccess, code, message, result)을 받습니다. */
@JsonIgnoreProperties(ignoreUnknown = true)
public record RiskAssessmentResponse(
        @JsonProperty("isSuccess") Boolean isSuccess,
        String code,
        String message,
        Result result
) {
    @JsonIgnoreProperties(ignoreUnknown = true)
    /** @param riskScore AI 모델이 산출한 위험 점수(예: 37.42) */
    public record Result(BigDecimal riskScore) {
    }
}
