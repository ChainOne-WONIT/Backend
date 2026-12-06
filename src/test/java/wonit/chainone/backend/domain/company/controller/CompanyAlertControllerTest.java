package wonit.chainone.backend.domain.company.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.company.dto.response.CompanyAlertResponse;
import wonit.chainone.backend.domain.company.dto.response.CompanyAlertResponse.AlertItem;
import wonit.chainone.backend.domain.company.service.CompanyAlertService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = CompanyAlertController.class)
@ContextConfiguration(classes = CompanyAlertControllerTest.TestApplication.class)
@Import({CompanyAlertController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class CompanyAlertControllerTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean CompanyAlertService alertService;

    @Test
    void companyCanReadCounterpartyAlerts() throws Exception {
        when(alertService.alerts(3L)).thenReturn(new CompanyAlertResponse(
                List.of(new AlertItem(5L, "동진산업(주)", "주의",
                        List.of("상환 지연 12일 (+20)", "발주 급감, 전월 대비 -45% (+20)"),
                        "진행 중인 발주 1건 7억 2,000만 원", null)),
                List.of(new AlertItem(3L, "청운테크(주)", "관심", List.of("지급 지연이 해소되었습니다."),
                        null, LocalDateTime.of(2026, 11, 10, 0, 0)))));

        mockMvc.perform(get("/api/v1/companies/alerts").header("Authorization", companyToken()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result.current[0].alertId").value(5))
                .andExpect(jsonPath("$.result.current[0].stage").value("주의"))
                .andExpect(jsonPath("$.result.current[0].reasons[1]").value("발주 급감, 전월 대비 -45% (+20)"))
                .andExpect(jsonPath("$.result.current[0].impact").value("진행 중인 발주 1건 7억 2,000만 원"))
                .andExpect(jsonPath("$.result.current[0].endAt").isEmpty())
                .andExpect(jsonPath("$.result.resolved[0].companyName").value("청운테크(주)"))
                .andExpect(jsonPath("$.result.resolved[0].endAt").value("2026-11-10T00:00:00"));
    }

    @Test
    void employeeTokenIsForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/companies/alerts").header("Authorization", "Bearer "
                        + new JwtTokenProvider(jwtEncoder, 60).createAccessToken("EMPLOYEE", 7L, "REVIEWER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(alertService);
    }

    @Test
    void missingTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/companies/alerts"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(alertService);
    }

    private String companyToken() {
        return "Bearer " + new JwtTokenProvider(jwtEncoder, 60).createAccessToken("COMPANY", 3L, "COMPANY");
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
