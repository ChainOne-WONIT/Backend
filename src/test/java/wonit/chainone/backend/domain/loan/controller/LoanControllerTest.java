package wonit.chainone.backend.domain.loan.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.loan.dto.response.LoanDetailResponse;
import wonit.chainone.backend.domain.loan.dto.response.LoanSummaryResponse;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.exception.LoanErrorCode;
import wonit.chainone.backend.domain.loan.service.LoanService;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = LoanController.class)
@ContextConfiguration(classes = LoanControllerTest.TestApplication.class)
@Import({LoanController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class LoanControllerTest {
    @Autowired MockMvc mockMvc;
    @MockitoBean LoanService loanService;

    @Test
    void reviewerGetsLoanList() throws Exception {
        when(loanService.getLoans("REQUESTED,HOLD", null, null)).thenReturn(List.of(new LoanSummaryResponse(
                14L, "청운테크(주)", 1002L, "PO-1002", "브래킷 도금", "에이스정밀(주)",
                new BigDecimal("320000000"), LoanStatus.REQUESTED, LocalDateTime.of(2026, 11, 22, 15, 30),
                null, null)));

        mockMvc.perform(get("/api/v1/loans")
                        .param("status", "REQUESTED,HOLD")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_REVIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result[0].loanId").value(14))
                .andExpect(jsonPath("$.result[0].companyName").value("청운테크(주)"))
                .andExpect(jsonPath("$.result[0].orderNumber").value("PO-1002"))
                .andExpect(jsonPath("$.result[0].buyerCompanyName").value("에이스정밀(주)"))
                .andExpect(jsonPath("$.result[0].loanAmount").value(320000000))
                .andExpect(jsonPath("$.result[0].status").value("REQUESTED"));
        verify(loanService).getLoans("REQUESTED,HOLD", null, null);
    }

    @Test
    void adminCanGetLoanList() throws Exception {
        when(loanService.getLoans(null, "청운", 902L)).thenReturn(List.of());

        mockMvc.perform(get("/api/v1/loans")
                        .param("companyName", "청운")
                        .param("companyId", "902")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_ADMIN"))))
                .andExpect(status().isOk());
        verify(loanService).getLoans(null, "청운", 902L);
    }

    @Test
    void companyIsForbidden() throws Exception {
        mockMvc.perform(get("/api/v1/loans")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_COMPANY"))))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
    }

    @Test
    void missingTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/loans/14").param("reason", "승인 심사"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void invalidStatusReturnsBadRequest() throws Exception {
        when(loanService.getLoans("DONE", null, null))
                .thenThrow(new GeneralException(LoanErrorCode.INVALID_LOAN_STATUS));

        mockMvc.perform(get("/api/v1/loans")
                        .param("status", "DONE")
                        .with(jwt().authorities(new SimpleGrantedAuthority("ROLE_REVIEWER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_LOAN_STATUS"));
    }

    @Test
    void reviewerGetsLoanDetailWithReason() throws Exception {
        when(loanService.getLoan(14L, 7L, "승인 심사")).thenReturn(new LoanDetailResponse(
                14L, "청운테크(주)", LocalDateTime.of(2026, 11, 22, 15, 30), new BigDecimal("320000000"),
                LoanStatus.REQUESTED, LoanReviewStatus.PENDING, null, null, null, null, null,
                new LoanDetailResponse.AccountInfo("020", "1005-402-551200"),
                new LoanDetailResponse.OrderInfo(1002L, "PO-1002", "브래킷 도금", new BigDecimal("400000000"),
                        "DELIVERED", LocalDate.of(2027, 1, 5)),
                new LoanDetailResponse.CreditLimitInfo(9L, new BigDecimal("500000000"), BigDecimal.ZERO),
                GradeStatus.WATCH));

        mockMvc.perform(get("/api/v1/loans/14")
                        .param("reason", "승인 심사")
                        .with(jwt().jwt(token -> token.subject("EMPLOYEE:7"))
                                .authorities(new SimpleGrantedAuthority("ROLE_REVIEWER"))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.loanId").value(14))
                .andExpect(jsonPath("$.result.reviewStatus").value("PENDING"))
                .andExpect(jsonPath("$.result.account.accountCode").value("1005-402-551200"))
                .andExpect(jsonPath("$.result.order.orderNumber").value("PO-1002"))
                .andExpect(jsonPath("$.result.creditLimit.approvedAmount").value(500000000))
                .andExpect(jsonPath("$.result.gradeStatus").value("WATCH"));
        verify(loanService).getLoan(14L, 7L, "승인 심사");
    }

    @Test
    void invalidReasonReturnsBadRequest() throws Exception {
        when(loanService.getLoan(14L, 7L, null)).thenThrow(new GeneralException(LoanErrorCode.INVALID_VIEW_REASON));

        mockMvc.perform(get("/api/v1/loans/14")
                        .with(jwt().jwt(token -> token.subject("EMPLOYEE:7"))
                                .authorities(new SimpleGrantedAuthority("ROLE_REVIEWER"))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("INVALID_VIEW_REASON"));
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
