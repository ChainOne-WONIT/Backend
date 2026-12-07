package wonit.chainone.backend.global.monitoring;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;

/**
 * 모니터링 지표 엔드포인트가 토큰 없이 열리는지 확인한다.
 * 운영에서는 management.server.port(8081)로 분리되지만, MockMvc는 한 포트만 다루므로 여기서는 같은 포트로 띄운다.
 */
@SpringBootTest(properties = {
        // 테스트용 application.yaml이 main 설정을 덮어쓰므로 운영 설정과 같은 값을 직접 넣는다
        "management.endpoints.web.exposure.include=health,info,prometheus",
        "management.metrics.tags.application=backend"})
@AutoConfigureMockMvc
class PrometheusEndpointTest {
    @Autowired
    MockMvc mockMvc;

    @Test
    void exposesPrometheusMetricsWithoutToken() throws Exception {
        EmployeeActionMetrics.record(LogActionType.APPROVE, LogOutcome.SUCCESS);

        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("chainone_employee_actions_total")))
                .andExpect(content().string(containsString("application=\"backend\"")));
    }

    @Test
    void healthIsOpenButOtherActuatorCallsAreDenied() throws Exception {
        mockMvc.perform(get("/actuator/health")).andExpect(status().isOk());
        mockMvc.perform(post("/actuator/prometheus")).andExpect(status().is4xxClientError());
    }

    @Test
    void apiStillRequiresToken() throws Exception {
        mockMvc.perform(get("/api/v1/employees/logs")).andExpect(status().isUnauthorized());
    }
}
