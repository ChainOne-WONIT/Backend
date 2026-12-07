package wonit.chainone.backend.domain.company.client;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.content;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

import java.math.BigDecimal;
import java.net.SocketTimeoutException;
import java.time.Duration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;
import wonit.chainone.backend.global.config.AiClientConfig;
import wonit.chainone.backend.global.config.AiServerProperties;

class AiRiskAssessmentClientTest {
    static final String BASE_URL = "http://ai.test";
    static final String PATH = "/api/v1/risk-assessments";

    MockRestServiceServer server;
    AiRiskAssessmentClient client;

    @BeforeEach
    void setUp() {
        AiServerProperties properties = new AiServerProperties(
                BASE_URL, "service-token", PATH, Duration.ofSeconds(1), Duration.ofSeconds(1));
        RestClient.Builder builder = AiClientConfig.configure(RestClient.builder(), properties);
        server = MockRestServiceServer.bindTo(builder).build();
        client = new AiRiskAssessmentClient(builder.build(), properties);
    }

    @Test
    void returnsRiskScoreAndSendsCompanyIdAndStockCodeWithServiceToken() {
        server.expect(requestTo(BASE_URL + PATH))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header("Authorization", "Bearer service-token"))
                .andExpect(content().json("{\"companyId\":12,\"stockCode\":\"005930\"}"))
                .andRespond(withSuccess("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.",
                         "result":{"riskScore":37.42},"error":null}
                        """, MediaType.APPLICATION_JSON));

        assertEquals(new BigDecimal("37.42"), client.assess(12L, "005930"));
        server.verify();
    }

    @Test
    void throwsWithErrorCodeWhenInputDataIsMissing() {
        server.expect(requestTo(BASE_URL + PATH))
                .andRespond(withStatus(HttpStatus.UNPROCESSABLE_CONTENT)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("""
                                {"isSuccess":false,"code":"AI_INPUT_DATA_MISSING","message":"지표 부족","result":null}
                                """));

        RiskAssessmentException exception = assertThrows(RiskAssessmentException.class, () -> client.assess(12L, "005930"));

        assertEquals(422, exception.getStatus());
        assertEquals("AI_INPUT_DATA_MISSING", exception.getCode());
        assertFalse(exception.isModelNotReady());
    }

    @Test
    void marksModelNotReadyOn503() {
        server.expect(requestTo(BASE_URL + PATH))
                .andRespond(withStatus(HttpStatus.SERVICE_UNAVAILABLE)
                        .contentType(MediaType.APPLICATION_JSON)
                        .body("{\"isSuccess\":false,\"code\":\"AI_MODEL_NOT_READY\",\"message\":\"준비 중\"}"));

        RiskAssessmentException exception = assertThrows(RiskAssessmentException.class, () -> client.assess(12L, "005930"));

        assertEquals("AI_MODEL_NOT_READY", exception.getCode());
        assertTrue(exception.isModelNotReady());
        assertTrue(exception.shouldStopJob());
        assertFalse(exception.isContractViolation());
    }

    @Test
    void keepsStatusWhenErrorBodyIsNotJson() {
        server.expect(requestTo(BASE_URL + PATH))
                .andRespond(withStatus(HttpStatus.INTERNAL_SERVER_ERROR).body("Internal Server Error"));

        RiskAssessmentException exception = assertThrows(RiskAssessmentException.class, () -> client.assess(12L, "005930"));

        assertEquals(500, exception.getStatus());
        assertNull(exception.getCode());
    }

    @Test
    void marksContractViolationWhenSuccessResponseHasNoRiskScore() {
        server.expect(requestTo(BASE_URL + PATH))
                .andRespond(withSuccess("{\"isSuccess\":true,\"code\":\"COMMON2000\",\"result\":null}",
                        MediaType.APPLICATION_JSON));

        RiskAssessmentException exception = assertThrows(RiskAssessmentException.class,
                () -> client.assess(12L, "005930"));

        assertTrue(exception.isContractViolation());
        assertTrue(exception.shouldStopJob());
    }

    @Test
    void marksContractViolationWhenAiStillSendsOldAlertCodeField() {
        // 이전 규격(result.alertCode)으로 응답하면 riskScore가 없으므로 규격 불일치로 봅니다.
        server.expect(requestTo(BASE_URL + PATH))
                .andRespond(withSuccess("""
                        {"isSuccess":true,"code":"COMMON2000","result":{"alertCode":2},"error":null}
                        """, MediaType.APPLICATION_JSON));

        RiskAssessmentException exception = assertThrows(RiskAssessmentException.class,
                () -> client.assess(12L, "005930"));

        assertTrue(exception.isContractViolation());
    }

    @Test
    void wrapsTimeout() {
        server.expect(requestTo(BASE_URL + PATH)).andRespond(withException(new SocketTimeoutException("timeout")));

        RiskAssessmentException exception = assertThrows(RiskAssessmentException.class, () -> client.assess(12L, "005930"));

        assertNull(exception.getStatus());
        assertFalse(exception.isModelNotReady());
    }
}
