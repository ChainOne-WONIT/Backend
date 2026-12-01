package wonit.chainone.backend.domain.credit.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.credit.dto.response.CreditRiskFactorResponse;
import wonit.chainone.backend.domain.credit.dto.response.CreditRiskResponse;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.RiskFactorType;
import wonit.chainone.backend.domain.credit.service.CreditRiskService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = CreditRiskController.class)
@ContextConfiguration(classes = CreditRiskControllerTest.TestApplication.class)
@Import({CreditRiskController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class CreditRiskControllerTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean CreditRiskService creditRiskService;

    @Test
    void companyReadsOwnCreditRisk() throws Exception {
        when(creditRiskService.getCreditRisk(5L)).thenReturn(new CreditRiskResponse(15, GradeStatus.STABLE,
                new BigDecimal("0.012000"), LocalDateTime.of(2026, 11, 30, 9, 0),
                List.of(new CreditRiskFactorResponse(RiskFactorType.POSITIVE, "업력 28년, 연체 없이 거래를 이어 오고 있습니다."))));

        mockMvc.perform(get("/api/v1/companies/me/credit-risk")
                        .with(jwt().jwt(token -> token.subject("COMPANY:5").claim("accountType", "COMPANY"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.score").value(15))
                .andExpect(jsonPath("$.result.gradeStatus").value("STABLE"))
                .andExpect(jsonPath("$.result.factors[0].type").value("POSITIVE"));
    }

    @Test
    void employeeTokenIsRejected() throws Exception {
        mockMvc.perform(get("/api/v1/companies/me/credit-risk")
                        .with(jwt().jwt(token -> token.subject("EMPLOYEE:3").claim("accountType", "EMPLOYEE"))))
                .andExpect(status().isForbidden());
        verifyNoInteractions(creditRiskService);
    }

    @Test
    void anonymousIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/companies/me/credit-risk"))
                .andExpect(status().isUnauthorized());
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
