package wonit.chainone.backend.domain.order.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.order.service.*;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(OrderQueryController.class)
@ContextConfiguration(classes = OrderQueryControllerTest.TestApplication.class)
@Import({OrderQueryController.class, OrderDecisionService.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class OrderDecisionControllerTest {
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean OrderRepository orders;
    @MockitoBean OrderQueryService queries;
    @MockitoBean OrderRegistrationService registration;
    @MockitoBean OrderAcceptanceService acceptance;
    @MockitoBean OrderDeliveryService delivery;
    @MockitoBean OrderPaymentService payment;
    private Order order;

    @BeforeEach
    void setUp() {
        var buyer = Company.builder().build();
        var supplier = Company.builder().build();
        ReflectionTestUtils.setField(buyer, "id", 1L);
        ReflectionTestUtils.setField(supplier, "id", 2L);
        order = Order.builder().buyer(buyer).supplier(supplier).orderStatus("PENDING").build();
        ReflectionTestUtils.setField(order, "id", 10L);
        when(orders.findByIdForUpdate(10L)).thenReturn(Optional.of(order));
    }

    @ParameterizedTest
    @CsvSource({"cancel,1,CANCELED", "reject,2,REJECTED"})
    void authorizedCompanyChangesPendingOrderWithoutBody(String action, long companyId, String status) throws Exception {
        mockMvc.perform(post(path(action)).header("Authorization", token("COMPANY", companyId, 300)))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.",
                         "result":{"orderId":10,"orderStatus":"%s"},"error":null}
                        """.formatted(status), org.springframework.test.json.JsonCompareMode.STRICT));
        assertThat(order.getOrderStatus()).isEqualTo(status);
        assertThat(order.getAcceptedAt()).isNull();
        verify(orders).flush();
    }

    @ParameterizedTest
    @CsvSource({"cancel,2", "cancel,3", "reject,1", "reject,3"})
    void wrongParticipantCannotChangeOrder(String action, long companyId) throws Exception {
        mockMvc.perform(post(path(action)).header("Authorization", token("COMPANY", companyId, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        assertThat(order.getOrderStatus()).isEqualTo("PENDING");
        verify(orders, never()).flush();
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"ACCEPTED", "DELIVERED", "RECEIVED", "PAID", "COMPLETED", "CANCELED", "REJECTED", "UNKNOWN"})
    void nonPendingStatesAreRejected(String state) throws Exception {
        ReflectionTestUtils.setField(order, "orderStatus", state);
        mockMvc.perform(post(path("cancel")).header("Authorization", token("COMPANY", 1, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        mockMvc.perform(post(path("reject")).header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        assertThat(order.getOrderStatus()).isEqualTo(state);
        verify(orders, never()).flush();
    }

    @ParameterizedTest
    @CsvSource({"cancel,1", "reject,2"})
    void repeatedDecisionCannotApplyTwice(String action, long companyId) throws Exception {
        mockMvc.perform(post(path(action)).header("Authorization", token("COMPANY", companyId, 300)))
                .andExpect(status().isOk());
        mockMvc.perform(post(path(action)).header("Authorization", token("COMPANY", companyId, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        verify(orders, times(1)).flush();
    }

    @ParameterizedTest
    @ValueSource(strings = {"cancel", "reject"})
    void missingOrderAndAuthenticationErrorsUseDocumentedCodes(String action) throws Exception {
        String path = path(action);
        mockMvc.perform(post(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
        mockMvc.perform(post(path).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        mockMvc.perform(post(path).header("Authorization", token("COMPANY", 1, -300)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
        mockMvc.perform(post(path).header("Authorization", token("EMPLOYEE", 1, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(orders);
        when(orders.findByIdForUpdate(10L)).thenReturn(Optional.empty());
        mockMvc.perform(post(path).header("Authorization", token("COMPANY", 1, 300)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @ParameterizedTest
    @CsvSource({"cancel,1", "reject,2"})
    void storageFailureUsesServerError(String action, long companyId) throws Exception {
        doThrow(new IllegalStateException("storage failed")).when(orders).flush();
        mockMvc.perform(post(path(action)).header("Authorization", token("COMPANY", companyId, 300)))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("SERVER_5001"));
    }

    private String path(String action) {
        return "/api/v1/companies/orders/10/" + action;
    }

    private String token(String type, long id, long expiresInSeconds) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(type + ":" + id).claim("accountType", type).claim("role", type)
                .issuedAt(now.minusSeconds(600)).expiresAt(now.plusSeconds(expiresInSeconds)).build();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
