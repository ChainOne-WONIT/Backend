package wonit.chainone.backend.domain.summary.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.summary.dto.response.LoanSummaryResponse;
import wonit.chainone.backend.domain.summary.dto.response.OperationSummaryResponse;
import wonit.chainone.backend.domain.summary.dto.response.ReviewSummaryResponse;
import wonit.chainone.backend.domain.summary.service.EmployeeSummaryService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = EmployeeSummaryController.class)
@ContextConfiguration(classes = EmployeeSummaryControllerTest.TestApplication.class)
@Import({EmployeeSummaryController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class EmployeeSummaryControllerTest {
    private static final LocalDate AS_OF = LocalDate.of(2026, 11, 23);

    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean EmployeeSummaryService summaryService;

    @Test
    void reviewerCanReadReviewSummary() throws Exception {
        when(summaryService.review(any(Jwt.class))).thenReturn(new ReviewSummaryResponse(AS_OF,
                new ReviewSummaryResponse.Counts(2, 3, 2, 2, 1, 0),
                new ReviewSummaryResponse.Product(new BigDecimal("20000000000"), new BigDecimal("4600000000"))));

        mockMvc.perform(get("/api/v1/employees/summary/review")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result.asOf").value("2026-11-23"))
                .andExpect(jsonPath("$.result.counts.reviewPending").value(3))
                .andExpect(jsonPath("$.result.counts.koditPending").value(1))
                .andExpect(jsonPath("$.result.counts.todayDone").value(0))
                .andExpect(jsonPath("$.result.product.approvedLimitSum").value(4600000000L));
    }

    @Test
    void adminCanReadLoanSummary() throws Exception {
        when(summaryService.loan(any(Jwt.class))).thenReturn(new LoanSummaryResponse(AS_OF,
                new LoanSummaryResponse.Counts(2, 3, 2, 2, 1),
                new LoanSummaryResponse.Product(new BigDecimal("20000000000"), new BigDecimal("4600000000"),
                        new BigDecimal("2130000000"))));

        mockMvc.perform(get("/api/v1/employees/summary/loan")
                        .header("Authorization", bearer("EMPLOYEE", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.counts.cautionCompanies").value(1))
                .andExpect(jsonPath("$.result.product.loanBalanceSum").value(2130000000L));
    }

    @Test
    void reviewerCanReadOperationSummary() throws Exception {
        when(summaryService.operation(any(Jwt.class))).thenReturn(new OperationSummaryResponse(AS_OF,
                new OperationSummaryResponse.Counts(2, 3, 2, 2),
                new OperationSummaryResponse.Product(new BigDecimal("20000000000"),
                        new BigDecimal("4600000000"), new BigDecimal("2130000000"),
                        new BigDecimal("15400000000"))));

        mockMvc.perform(get("/api/v1/employees/summary/operation")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.counts.signupPending").value(2))
                .andExpect(jsonPath("$.result.product.remainingGuarantee").value(15400000000L));
    }

    @Test
    void companyTokenIsForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/employees/summary/review")
                        .header("Authorization", bearer("COMPANY", "COMPANY")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(summaryService);
    }

    @Test
    void missingTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/employees/summary/loan"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(summaryService);
    }

    private String bearer(String accountType, String role) {
        return "Bearer " + new JwtTokenProvider(jwtEncoder, 60)
                .createAccessToken(accountType, 7L, role);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
