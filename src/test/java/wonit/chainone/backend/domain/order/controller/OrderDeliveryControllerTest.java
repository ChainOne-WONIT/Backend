package wonit.chainone.backend.domain.order.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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
import wonit.chainone.backend.domain.order.entity.Delivery;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.DeliveryRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.order.service.*;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(OrderQueryController.class)
@ContextConfiguration(classes = OrderQueryControllerTest.TestApplication.class)
@Import({OrderQueryController.class, OrderDeliveryService.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class OrderDeliveryControllerTest {
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderDecisionService orderDecisionService;
    private static final String DELIVERY = "/api/v1/companies/orders/10/deliveries";
    private static final String CONFIRM = DELIVERY + "/confirm";
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean OrderRepository orders;
    @MockitoBean DeliveryRepository deliveries;
    @MockitoBean OrderQueryService queries;
    @MockitoBean OrderRegistrationService registration;
    @MockitoBean OrderAcceptanceService acceptance;
    @MockitoBean OrderPaymentService payments;
    @MockitoBean Clock clock;
    private Order order;
    private Delivery delivery;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-01T03:00:00Z"));
        when(clock.getZone()).thenReturn(ZoneId.of("Asia/Seoul"));
        Company buyer = Company.builder().build();
        Company supplier = Company.builder().build();
        ReflectionTestUtils.setField(buyer, "id", 1L);
        ReflectionTestUtils.setField(supplier, "id", 2L);
        order = Order.builder().buyer(buyer).supplier(supplier).orderStatus("ACCEPTED")
                .deliveryDueDate(LocalDate.of(2026, 12, 1)).build();
        ReflectionTestUtils.setField(order, "id", 10L);
        delivery = Delivery.builder().order(order).registeredAt(LocalDateTime.of(2026, 11, 30, 12, 0))
                .autoConfirmed(false).build();
        when(orders.findByIdForUpdate(10L)).thenReturn(Optional.of(order));
        when(deliveries.findFirstByOrderIdOrderByIdDesc(10L)).thenReturn(Optional.of(delivery));
        when(deliveries.saveAndFlush(any(Delivery.class))).thenAnswer(invocation -> {
            Delivery saved = invocation.getArgument(0);
            ReflectionTestUtils.setField(saved, "id", 51L);
            return saved;
        });
    }

    @Test
    void registersTodayAndSixtyDayDeadline() throws Exception {
        mockMvc.perform(post(DELIVERY).header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.","error":null,
                        "result":{"orderId":10,"orderStatus":"DELIVERED","deliveryId":51,"deliveryDate":"2026-12-01",
                        "isDelayed":false,"paymentDeadline":"2027-01-30"}}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
        var saved = org.mockito.ArgumentCaptor.forClass(Delivery.class);
        verify(deliveries).saveAndFlush(saved.capture());
        assertThat(saved.getValue().getRegisteredAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 12, 0));
        assertThat(saved.getValue().getAutoConfirmed()).isFalse();
    }

    @Test
    void marksLateDelivery() throws Exception {
        ReflectionTestUtils.setField(order, "deliveryDueDate", LocalDate.of(2026, 11, 30));
        mockMvc.perform(post(DELIVERY).header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.isDelayed").value(true));
    }

    @Test
    void buyerConfirmsReceiptWithoutBody() throws Exception {
        ReflectionTestUtils.setField(order, "orderStatus", "DELIVERED");
        mockMvc.perform(post(CONFIRM).header("Authorization", token("COMPANY", 1, 300)))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.","error":null,
                        "result":{"orderId":10,"orderStatus":"RECEIVED","receiptConfirmedAt":"2026-12-01T12:00:00",
                        "isAutoConfirmed":false}}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
        assertThat(delivery.getReceiptConfirmedAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 12, 0));
    }

    @Test
    void duplicateRequestsDoNotCreateOrOverwriteRecords() throws Exception {
        mockMvc.perform(post(DELIVERY).header("Authorization", token("COMPANY", 2, 300))).andExpect(status().isOk());
        mockMvc.perform(post(DELIVERY).header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        verify(deliveries, times(1)).saveAndFlush(any());
        mockMvc.perform(post(CONFIRM).header("Authorization", token("COMPANY", 1, 300))).andExpect(status().isOk());
        var time = delivery.getReceiptConfirmedAt();
        mockMvc.perform(post(CONFIRM).header("Authorization", token("COMPANY", 1, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        assertThat(delivery.getReceiptConfirmedAt()).isEqualTo(time);
    }

    @ParameterizedTest
    @ValueSource(longs = {1, 3})
    void deliveryRequiresSupplier(long id) throws Exception {
        mockMvc.perform(post(DELIVERY).header("Authorization", token("COMPANY", id, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verify(deliveries, never()).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(longs = {2, 3})
    void confirmationRequiresBuyer(long id) throws Exception {
        ReflectionTestUtils.setField(order, "orderStatus", "DELIVERED");
        mockMvc.perform(post(CONFIRM).header("Authorization", token("COMPANY", id, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        assertThat(delivery.getReceiptConfirmedAt()).isNull();
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "ACCEPTED", "DELIVERED", "RECEIVED", "PAID", "COMPLETED", "REJECTED", "CANCELLED"})
    void stateMustMatchOperation(String state) throws Exception {
        ReflectionTestUtils.setField(order, "orderStatus", state);
        if (!"ACCEPTED".equals(state)) {
            mockMvc.perform(post(DELIVERY).header("Authorization", token("COMPANY", 2, 300)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        }
        ReflectionTestUtils.setField(order, "orderStatus", state);
        if (!"DELIVERED".equals(state)) {
            mockMvc.perform(post(CONFIRM).header("Authorization", token("COMPANY", 1, 300)))
                    .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        }
    }

    @Test
    void missingOrAlreadyConfirmedDeliveryIsConflict() throws Exception {
        ReflectionTestUtils.setField(order, "orderStatus", "DELIVERED");
        when(deliveries.findFirstByOrderIdOrderByIdDesc(10L)).thenReturn(Optional.empty());
        mockMvc.perform(post(CONFIRM).header("Authorization", token("COMPANY", 1, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DELIVERY_STATE_CONFLICT"));
        when(deliveries.findFirstByOrderIdOrderByIdDesc(10L)).thenReturn(Optional.of(delivery));
        delivery.confirmReceipt(LocalDateTime.now(clock), true);
        mockMvc.perform(post(CONFIRM).header("Authorization", token("COMPANY", 1, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("DELIVERY_STATE_CONFLICT"));
    }

    @ParameterizedTest
    @ValueSource(strings = {DELIVERY, CONFIRM})
    void authAndMissingOrderErrors(String path) throws Exception {
        mockMvc.perform(post(path)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
        mockMvc.perform(post(path).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        mockMvc.perform(post(path).header("Authorization", token("COMPANY", 2, -300)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
        mockMvc.perform(post(path).header("Authorization", token("EMPLOYEE", 2, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(orders);
        when(orders.findByIdForUpdate(10L)).thenReturn(Optional.empty());
        mockMvc.perform(post(path).header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void storageFailureUsesServerError() throws Exception {
        doThrow(new IllegalStateException()).when(deliveries).saveAndFlush(any());
        mockMvc.perform(post(DELIVERY).header("Authorization", token("COMPANY", 2, 300)))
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
