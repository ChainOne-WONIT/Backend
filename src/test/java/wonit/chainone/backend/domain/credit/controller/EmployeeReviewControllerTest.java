package wonit.chainone.backend.domain.credit.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.argThat;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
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
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.credit.dto.request.ReviewViewRequest;
import wonit.chainone.backend.domain.credit.dto.response.ReviewApplicationDetailResponse;
import wonit.chainone.backend.domain.credit.dto.response.ReviewApplicationPageResponse;
import wonit.chainone.backend.domain.credit.dto.response.ReviewDashboardResponse;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.service.EmployeeReviewService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = EmployeeReviewController.class)
@ContextConfiguration(classes = EmployeeReviewControllerTest.TestApplication.class)
@Import({EmployeeReviewController.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class EmployeeReviewControllerTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean EmployeeReviewService reviewService;

    @Test
    void reviewerCanReadDashboard() throws Exception {
        var response = new ReviewDashboardResponse(LocalDateTime.of(2026, 11, 30, 10, 0),
                new ReviewDashboardResponse.StatusCounts(2, 1, 1, 0, 0, 0),
                new ReviewDashboardResponse.WorkQueueCounts(0, 0, 0, 0),
                List.of(), List.of(),
                new ReviewDashboardResponse.Capacity("KRW", new BigDecimal("20000000000"),
                        BigDecimal.ZERO, BigDecimal.ZERO, BigDecimal.ZERO, new BigDecimal("20000000000")),
                List.of());
        when(reviewService.dashboard(isNull(), isNull(), isNull(), any(Jwt.class))).thenReturn(response);

        mockMvc.perform(get("/api/v1/employees/review/dashboard")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.statusCounts.reviewing").value(1));
    }

    @Test
    void companyTokenCannotReadDashboard() throws Exception {
        mockMvc.perform(get("/api/v1/employees/review/dashboard")
                        .header("Authorization", bearer("COMPANY", "COMPANY")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(reviewService);
    }

    @Test
    void adminCannotReadReviewApplications() throws Exception {
        mockMvc.perform(get("/api/v1/employees/review/applications")
                        .header("Authorization", bearer("EMPLOYEE", "ADMIN")))
                .andExpect(status().isForbidden());
        verifyNoInteractions(reviewService);
    }

    @Test
    void reviewerCanFilterApplicationList() throws Exception {
        when(reviewService.applications(any(), any(), eq("신청"), eq(LimitApplicationStatus.REVIEWING), isNull(),
                eq(0), eq(20), any(Jwt.class)))
                .thenReturn(new ReviewApplicationPageResponse(List.of(), 0, 0, 20, 0));

        mockMvc.perform(get("/api/v1/employees/review/applications")
                        .param("from", "2026-11-01").param("to", "2026-11-30")
                        .param("companyName", "신청").param("status", "REVIEWING")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.totalElements").value(0));
    }

    @Test
    void invalidListStatusReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/employees/review/applications")
                        .param("status", "UNKNOWN")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void negativePageReturnsBadRequest() throws Exception {
        mockMvc.perform(get("/api/v1/employees/review/applications")
                        .param("page", "-1")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isBadRequest());
    }

    @Test
    void viewingRequiresReasonCode() throws Exception {
        mockMvc.perform(post("/api/v1/employees/review/applications/31/view")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"detailReason\":\"11월 신규 신청\"}"))
                .andExpect(status().isBadRequest());
        verify(reviewService, never()).viewApplication(any(), any(), any());
    }

    @Test
    void validReasonIsPassedToAuditedView() throws Exception {
        when(reviewService.viewApplication(eq(31L), any(ReviewViewRequest.class), any(Jwt.class)))
                .thenReturn(new ReviewApplicationDetailResponse(31L, "신청기업", "발주기업", null,
                        LimitApplicationStatus.REVIEWING, null, 0, null, List.of(),
                        null, null, null, List.of(), null, null, null, "NEW"));

        mockMvc.perform(post("/api/v1/employees/review/applications/31/view")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER"))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"reasonCode\":\"LIMIT_REVIEW\",\"detailReason\":\"11월 신규 신청\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.limitApplicationId").value(31));
        verify(reviewService).viewApplication(eq(31L),
                argThat(request -> request.reasonCode().name().equals("LIMIT_REVIEW")), any(Jwt.class));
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
