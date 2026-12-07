package wonit.chainone.backend.domain.order.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
import wonit.chainone.backend.domain.order.service.OrderAcceptanceService;
import wonit.chainone.backend.domain.order.service.OrderQueryService;
import wonit.chainone.backend.domain.order.service.OrderRegistrationService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(OrderQueryController.class)
@ContextConfiguration(classes = OrderQueryControllerTest.TestApplication.class)
@Import({OrderQueryController.class, OrderAcceptanceService.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class OrderAcceptanceControllerTest {
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderDecisionService orderDecisionService;
    private static final String PATH = "/api/v1/companies/orders/10/accept";
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean OrderRepository orderRepository;
    @MockitoBean OrderQueryService orderQueryService;
    @MockitoBean OrderRegistrationService orderRegistrationService;
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderDeliveryService orderDeliveryService;
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderPaymentService orderPaymentService;
    private Order order;

    @BeforeEach
    void setUp() {
        var supplier = Company.builder().companyName("공급 기업").build();
        ReflectionTestUtils.setField(supplier, "id", 2L);
        var buyer = Company.builder().companyName("구매 기업").build();
        ReflectionTestUtils.setField(buyer, "id", 1L);
        order = Order.builder().buyer(buyer).supplier(supplier).orderStatus("PENDING").build();
        ReflectionTestUtils.setField(order, "id", 10L);
        when(orderRepository.findByIdForUpdate(10L)).thenReturn(Optional.of(order));
    }

    @Test
    void supplierAcceptsWithoutBody() throws Exception {
        LocalDateTime before = LocalDateTime.now();
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 2L, 300)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.isSuccess").value(true))
                .andExpect(jsonPath("$.code").value("COMMON2000"))
                .andExpect(jsonPath("$.message").value("성공적으로 처리되었습니다."))
                .andExpect(jsonPath("$.result.orderId").value(10))
                .andExpect(jsonPath("$.result.orderStatus").value("ACCEPTED"))
                .andExpect(jsonPath("$.result.acceptedAt").exists())
                .andExpect(jsonPath("$.result", org.hamcrest.Matchers.aMapWithSize(3)));
        assertThat(order.getAcceptedAt()).isBetween(before, LocalDateTime.now());
        verify(orderRepository).flush();
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 3})
    void buyerAndUnrelatedCompanyCannotAccept(long companyId) throws Exception {
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", companyId, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        assertThat(order.getOrderStatus()).isEqualTo("PENDING");
        assertThat(order.getAcceptedAt()).isNull();
        verify(orderRepository, never()).flush();
    }

    @Test
    void missingOrderReturnsNotFound() throws Exception {
        when(orderRepository.findByIdForUpdate(10L)).thenReturn(Optional.empty());
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 2L, 300)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"ACCEPTED", "DELIVERED", "RECEIVED", "PAID", "COMPLETED", "REJECTED", "CANCELLED"})
    void onlyPendingOrderCanBeAccepted(String status) throws Exception {
        ReflectionTestUtils.setField(order, "orderStatus", status);
        var originalTime = LocalDateTime.of(2026, 11, 30, 9, 10);
        ReflectionTestUtils.setField(order, "acceptedAt", originalTime);
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 2L, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        assertThat(order.getOrderStatus()).isEqualTo(status);
        assertThat(order.getAcceptedAt()).isEqualTo(originalTime);
        verify(orderRepository, never()).flush();
    }

    @Test
    void duplicateRequestDoesNotOverwriteAcceptanceTime() throws Exception {
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 2L, 300))).andExpect(status().isOk());
        var acceptedAt = order.getAcceptedAt();
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 2L, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        assertThat(order.getAcceptedAt()).isEqualTo(acceptedAt);
        verify(orderRepository, times(1)).flush();
    }

    @Test
    void authenticationErrorsUseDocumentedCodes() throws Exception {
        mockMvc.perform(post(PATH)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
        mockMvc.perform(post(PATH).header("Authorization", "Bearer invalid")).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 2L, -300)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
        mockMvc.perform(post(PATH).header("Authorization", token("EMPLOYEE", 2L, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(orderRepository);
    }

    @Test
    void storageErrorReturnsServerCode() throws Exception {
        doThrow(new IllegalStateException("storage failed")).when(orderRepository).flush();
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 2L, 300)))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("SERVER_5001"));
    }

    private String token(String type, long id, long expiresInSeconds) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(type + ":" + id).claim("accountType", type).claim("role", type)
                .issuedAt(now.minusSeconds(600)).expiresAt(now.plusSeconds(expiresInSeconds)).build();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
