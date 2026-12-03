package wonit.chainone.backend.domain.message.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.verify;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.message.dto.response.EmployeeMessageResponse;
import wonit.chainone.backend.domain.message.exception.MessageErrorCode;
import wonit.chainone.backend.domain.message.service.EmployeeMessageService;
import wonit.chainone.backend.domain.notice.controller.EmployeeNoticeController;
import wonit.chainone.backend.domain.notice.dto.response.NoticeListResponse;
import wonit.chainone.backend.domain.notice.service.EmployeeNoticeService;
import wonit.chainone.backend.domain.order.controller.OrderChainController;
import wonit.chainone.backend.domain.order.dto.response.OrderChainResponse;
import wonit.chainone.backend.domain.order.service.OrderChainService;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = {EmployeeMessageController.class, EmployeeNoticeController.class,
        OrderChainController.class})
@ContextConfiguration(classes = BankCommonControllerTest.TestApplication.class)
@Import({EmployeeMessageController.class, EmployeeNoticeController.class, OrderChainController.class,
        SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class BankCommonControllerTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean EmployeeMessageService messageService;
    @MockitoBean EmployeeNoticeService noticeService;
    @MockitoBean OrderChainService orderChainService;

    @Test
    void reviewerCanReadMessages() throws Exception {
        when(messageService.messages(any(Jwt.class))).thenReturn(List.of(new EmployeeMessageResponse(
                "notice-3", LocalDateTime.of(2026, 11, 23, 9, 0), "공지", false,
                "경보 단계 기준 변경", "주의 기준 45점 → 50점", "/bank/review/notices", true)));

        mockMvc.perform(get("/api/v1/employees/messages").header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.result[0].messageId").value("notice-3"))
                .andExpect(jsonPath("$.result[0].readOnOpen").value(true))
                .andExpect(jsonPath("$.result[0].to").value("/bank/review/notices"));
    }

    @Test
    void adminCanMarkMessageRead() throws Exception {
        mockMvc.perform(post("/api/v1/employees/messages/notice-3/read")
                        .header("Authorization", bearer("EMPLOYEE", "ADMIN")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.result").doesNotExist());
        verify(messageService).read(eq("notice-3"), any(Jwt.class));
    }

    @Test
    void unknownMessageReturnsNotFound() throws Exception {
        doThrow(new GeneralException(MessageErrorCode.MESSAGE_NOT_FOUND))
                .when(messageService).read(eq("notice-99"), any(Jwt.class));

        mockMvc.perform(post("/api/v1/employees/messages/notice-99/read")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("MESSAGE_NOT_FOUND"));
    }

    @Test
    void reviewerCanReadNotices() throws Exception {
        when(noticeService.notices(any(Jwt.class))).thenReturn(new NoticeListResponse(List.of(
                new NoticeListResponse.Notice(3L, "공지", "경보 단계 기준 변경", List.of("심사", "여신", "운영"),
                        LocalDate.of(2026, 11, 20), "박서진", List.of("본문"))), List.of()));

        mockMvc.perform(get("/api/v1/employees/notices").header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.notices[0].noticeId").value(3))
                .andExpect(jsonPath("$.result.notices[0].postedAt").value("2026-11-20"))
                .andExpect(jsonPath("$.result.notices[0].companyId").doesNotExist())
                .andExpect(jsonPath("$.result.rules").isEmpty());
    }

    @Test
    void chainsAcceptRepeatedCompanyNameAndTier() throws Exception {
        when(orderChainService.chains(eq(List.of("청운테크(주)", "동진산업(주)")), eq("3차"), any(Jwt.class)))
                .thenReturn(List.of(new OrderChainResponse(1001L, "한성모터스(주)",
                        new BigDecimal("1000000000"), new BigDecimal("900000000"),
                        List.of(new OrderChainResponse.Node(1L, "한성모터스(주)", "시작 기업", "정상")),
                        List.of(new OrderChainResponse.ChainOrder(1001L, "PO-1001", "한성모터스(주)",
                                "에이스정밀(주)", new BigDecimal("1000000000"), "DELIVERED",
                                new OrderChainResponse.ChainLoan(1L, new BigDecimal("500000000"),
                                        LoanStatus.EXECUTED))))));

        mockMvc.perform(get("/api/v1/employees/orders/chains")
                        .param("companyName", "청운테크(주)").param("companyName", "동진산업(주)")
                        .param("tier", "3차")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].rootOrderId").value(1001))
                .andExpect(jsonPath("$.result[0].leafOrderId").doesNotExist())
                .andExpect(jsonPath("$.result[0].nodes[0].tier").value("시작 기업"))
                .andExpect(jsonPath("$.result[0].orders[0].loan.status").value("EXECUTED"));
    }

    @Test
    void invalidTierReturnsBadRequest() throws Exception {
        when(orderChainService.chains(isNull(), eq("4단계"), any(Jwt.class)))
                .thenThrow(new GeneralException(GeneralErrorCode.INVALID_PARAMETER, "tier"));

        mockMvc.perform(get("/api/v1/employees/orders/chains").param("tier", "4단계")
                        .header("Authorization", bearer("EMPLOYEE", "REVIEWER")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
    }

    @Test
    void companyTokenIsForbiddenOnAllBankCommonApis() throws Exception {
        String company = bearer("COMPANY", "COMPANY");
        mockMvc.perform(get("/api/v1/employees/messages").header("Authorization", company))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/v1/employees/messages/notice-3/read").header("Authorization", company))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/employees/notices").header("Authorization", company))
                .andExpect(status().isForbidden());
        mockMvc.perform(get("/api/v1/employees/orders/chains").header("Authorization", company))
                .andExpect(status().isForbidden());
        verifyNoInteractions(messageService, noticeService, orderChainService);
    }

    @Test
    void missingTokenIsUnauthorized() throws Exception {
        mockMvc.perform(get("/api/v1/employees/notices")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/v1/employees/orders/chains")).andExpect(status().isUnauthorized());
        verifyNoInteractions(noticeService, orderChainService);
    }

    private String bearer(String accountType, String role) {
        return "Bearer " + new JwtTokenProvider(jwtEncoder, 60).createAccessToken(accountType, 7L, role);
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
