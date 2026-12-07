package wonit.chainone.backend.domain.company.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.company.dto.request.CompanyEventRequest;
import wonit.chainone.backend.domain.company.dto.response.AlertActionResponse;
import wonit.chainone.backend.domain.company.dto.response.CompanyEventResponse;
import wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse;
import wonit.chainone.backend.domain.company.enums.CompanyEventType;
import wonit.chainone.backend.domain.company.exception.LoanMonitoringErrorCode;
import wonit.chainone.backend.domain.company.service.AlertActionService;
import wonit.chainone.backend.domain.company.service.CompanyEventService;
import wonit.chainone.backend.domain.loan.dto.response.LoanRejectResponse;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.exception.LoanRejectErrorCode;
import wonit.chainone.backend.domain.loan.service.EmployeeLoanRejectService;
import wonit.chainone.backend.domain.order.dto.response.PaymentDelayResponse;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;
import wonit.chainone.backend.domain.order.service.PaymentDelayService;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = EmployeeLoanMonitoringController.class)
@ContextConfiguration(classes = EmployeeLoanMonitoringControllerTest.TestApplication.class)
@Import({EmployeeLoanMonitoringController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class EmployeeLoanMonitoringControllerTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean CompanyEventService eventService;
    @MockitoBean PaymentDelayService paymentDelayService;
    @MockitoBean AlertActionService alertActionService;
    @MockitoBean EmployeeLoanRejectService loanRejectService;
    @MockitoBean wonit.chainone.backend.domain.company.service.EmployeeRiskAlertService riskAlertService;

    @Test
    void reviewerCanListEvents() throws Exception {
        when(eventService.events(eq("청운"), any(Jwt.class))).thenReturn(List.of(new CompanyEventResponse(1L, 3L,
                "청운테크(주)", CompanyEventType.CREDIT_RATING_DOWNGRADED, LocalDate.of(2026, 11, 8),
                "이도윤", LocalDateTime.of(2026, 11, 8, 9, 0))));

        mockMvc.perform(get("/api/v1/employees/company-events").param("companyName", "청운")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].eventType").value("CREDIT_RATING_DOWNGRADED"))
                .andExpect(jsonPath("$.result[0].employeeName").value("이도윤"));
    }

    @Test
    void employeeCanSearchEventCompanies() throws Exception {
        when(eventService.searchCompanies(eq("청운"), any(Jwt.class))).thenReturn(
                List.of(new CounterpartyResponse(3L, "청운테크(주)", "124-81-20011")));

        mockMvc.perform(get("/api/v1/employees/company-events/companies").param("keyword", "청운")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].companyId").value(3))
                .andExpect(jsonPath("$.result[0].companyName").value("청운테크(주)"))
                .andExpect(jsonPath("$.result[0].businessNo").value("124-81-20011"));
    }

    @Test
    void reviewerCanRegisterEvent() throws Exception {
        when(eventService.register(any(CompanyEventRequest.class), any(Jwt.class))).thenReturn(
                new CompanyEventResponse(4L, 1L, "한성모터스(주)", CompanyEventType.TAX_ARREARS,
                        LocalDate.of(2026, 11, 30), "이도윤", LocalDateTime.of(2026, 12, 1, 10, 0)));

        mockMvc.perform(post("/api/v1/employees/company-events")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyId\":1,\"eventType\":\"TAX_ARREARS\",\"occurredOn\":\"2026-11-30\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.companyEventId").value(4));
    }

    @Test
    void registerEventValidatesBodyAndMapsFutureDate() throws Exception {
        mockMvc.perform(post("/api/v1/employees/company-events")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"eventType\":\"TAX_ARREARS\"}"))
                .andExpect(status().isBadRequest());

        when(eventService.register(any(CompanyEventRequest.class), any(Jwt.class)))
                .thenThrow(new GeneralException(LoanMonitoringErrorCode.OCCURRED_ON_IN_FUTURE));
        mockMvc.perform(post("/api/v1/employees/company-events")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"companyId\":1,\"eventType\":\"TAX_ARREARS\",\"occurredOn\":\"2099-01-01\"}"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void reviewerCanListPaymentDelays() throws Exception {
        when(paymentDelayService.payments(eq(ReceiptStatus.NOT_RECEIVED), isNull(), any(Jwt.class))).thenReturn(
                List.of(new PaymentDelayResponse(21L, 994L, "PO-0994", "표면 코팅", 3L, "청운테크(주)", 4L,
                        "동진산업(주)", new BigDecimal("90000000"), LocalDate.of(2026, 11, 5), 18L,
                        ReceiptStatus.NOT_RECEIVED)));

        mockMvc.perform(get("/api/v1/employees/orders/payments").param("receiptStatus", "NOT_RECEIVED")
                        .header("Authorization", bearer("EMPLOYEE", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].delayDays").value(18));
    }

    @Test
    void reviewerCanRecordAlertAction() throws Exception {
        when(alertActionService.record(eq(5L), eq("관찰 강화"), any(Jwt.class))).thenReturn(
                new AlertActionResponse(5L, "관찰 강화", "이도윤", LocalDateTime.of(2026, 11, 21, 11, 20)));

        mockMvc.perform(post("/api/v1/employees/alerts/5/actions")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\"관찰 강화\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.actionType").value("관찰 강화"));
    }

    @Test
    void alertActionRequiresActionType() throws Exception {
        mockMvc.perform(post("/api/v1/employees/alerts/5/actions")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"actionType\":\" \"}"))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(alertActionService);
    }

    @Test
    void reviewerCanRejectLoan() throws Exception {
        when(loanRejectService.reject(eq(14L), eq("거래 실재성 확인 불가"), any(Jwt.class)))
                .thenReturn(new LoanRejectResponse(14L, LoanReviewStatus.REJECTED, "거래 실재성 확인 불가"));

        mockMvc.perform(post("/api/v1/employees/loans/14/reject")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewReason\":\"거래 실재성 확인 불가\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.reviewStatus").value("REJECTED"));
    }

    @Test
    void rejectLoanRequiresReasonAndMapsConflict() throws Exception {
        mockMvc.perform(post("/api/v1/employees/loans/14/reject")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest());

        when(loanRejectService.reject(eq(14L), any(), any(Jwt.class)))
                .thenThrow(new GeneralException(LoanRejectErrorCode.LOAN_NOT_UNDER_REVIEW));
        mockMvc.perform(post("/api/v1/employees/loans/14/reject")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewReason\":\"사유\"}"))
                .andExpect(status().isConflict());
    }

    @Test
    void requiresEmployeeToken() throws Exception {
        mockMvc.perform(get("/api/v1/employees/company-events"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(post("/api/v1/employees/loans/14/reject")
                        .header("Authorization", bearer("COMPANY", "COMPANY"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reviewReason\":\"사유\"}"))
                .andExpect(status().isForbidden());
        verifyNoInteractions(eventService, loanRejectService);
    }

    private String bearer(String accountType, String role) {
        return "Bearer " + new JwtTokenProvider(jwtEncoder, 60).createAccessToken(accountType, 7L, role);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
