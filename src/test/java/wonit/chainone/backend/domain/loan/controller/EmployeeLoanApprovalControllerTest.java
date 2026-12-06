package wonit.chainone.backend.domain.loan.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import wonit.chainone.backend.domain.loan.dto.response.LoanApprovalResponse;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.exception.LoanApprovalErrorCode;
import wonit.chainone.backend.domain.loan.service.EmployeeLoanApprovalService;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = EmployeeLoanApprovalController.class)
@ContextConfiguration(classes = EmployeeLoanApprovalControllerTest.TestApplication.class)
@Import({EmployeeLoanApprovalController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class EmployeeLoanApprovalControllerTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean EmployeeLoanApprovalService approvalService;
    @MockitoBean wonit.chainone.backend.domain.loan.service.EmployeeLoanHoldService holdService;

    @Test
    void reviewerCanApproveLoan() throws Exception {
        when(approvalService.approve(eq(14L), any(Jwt.class))).thenReturn(new LoanApprovalResponse(14L,
                LoanStatus.EXECUTED, LoanReviewStatus.APPROVED, LocalDate.of(2026, 11, 23),
                LocalDate.of(2027, 3, 6), "이도윤"));

        mockMvc.perform(post("/api/v1/employees/loans/14/approve")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result.loanId").value(14))
                .andExpect(jsonPath("$.result.status").value("EXECUTED"))
                .andExpect(jsonPath("$.result.reviewStatus").value("APPROVED"))
                .andExpect(jsonPath("$.result.loanExecutionDate").value("2026-11-23"))
                .andExpect(jsonPath("$.result.loanExpirationDate").value("2027-03-06"))
                .andExpect(jsonPath("$.result.employeeName").value("이도윤"));
    }

    @Test
    void conflictIsReturnedAs409() throws Exception {
        when(approvalService.approve(eq(14L), any(Jwt.class)))
                .thenThrow(new GeneralException(LoanApprovalErrorCode.LOAN_NOT_PENDING));

        mockMvc.perform(post("/api/v1/employees/loans/14/approve")
                        .header("Authorization", bearer("EMPLOYEE", "ADMIN")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("LOAN_NOT_PENDING"));
    }

    @Test
    void companyTokenIsForbidden() throws Exception {
        mockMvc.perform(post("/api/v1/employees/loans/14/approve")
                        .header("Authorization", bearer("COMPANY", "COMPANY")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(approvalService);
    }

    @Test
    void missingTokenIsUnauthorized() throws Exception {
        mockMvc.perform(post("/api/v1/employees/loans/14/approve"))
                .andExpect(status().isUnauthorized());
        verifyNoInteractions(approvalService);
    }

    private String bearer(String accountType, String role) {
        return "Bearer " + new JwtTokenProvider(jwtEncoder, 60).createAccessToken(accountType, 7L, role);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
