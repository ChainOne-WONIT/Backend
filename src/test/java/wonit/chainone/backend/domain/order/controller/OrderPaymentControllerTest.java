package wonit.chainone.backend.domain.order.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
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
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.order.repository.OrderPaymentRepository;
import wonit.chainone.backend.domain.order.service.*;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(OrderQueryController.class)
@ContextConfiguration(classes = OrderQueryControllerTest.TestApplication.class)
@Import({OrderQueryController.class, OrderPaymentService.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class OrderPaymentControllerTest {
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderDecisionService orderDecisionService;
    private static final String PATH = "/api/v1/companies/orders/10/payments";
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean OrderRepository orders;
    @MockitoBean OrderPaymentRepository payments;
    @MockitoBean LoanRepository loans;
    @MockitoBean wonit.chainone.backend.domain.loan.repository.LoanRepaymentRepository repayments;
    @MockitoBean OrderQueryService queries;
    @MockitoBean OrderRegistrationService registration;
    @MockitoBean OrderAcceptanceService acceptance;
    @MockitoBean OrderDeliveryService delivery;
    @MockitoBean Clock clock;
    private Order order;

    @BeforeEach
    void setUp() {
        when(clock.instant()).thenReturn(Instant.parse("2026-12-01T03:00:00Z"));
        when(clock.getZone()).thenReturn(ZoneId.of("Asia/Seoul"));
        var buyer = Company.builder().build();
        var supplier = Company.builder().build();
        ReflectionTestUtils.setField(buyer, "id", 1L);
        ReflectionTestUtils.setField(supplier, "id", 2L);
        order = Order.builder().buyer(buyer).supplier(supplier).orderStatus("RECEIVED")
                .orderAmount(new BigDecimal("720000000")).deliveryDueDate(LocalDate.of(2020, 1, 1)).build();
        ReflectionTestUtils.setField(order, "id", 10L);
        when(orders.findByIdForUpdate(10L)).thenReturn(Optional.of(order));
        when(payments.saveAndFlush(any(OrderPayment.class))).thenAnswer(invocation -> {
            OrderPayment payment = invocation.getArgument(0);
            ReflectionTestUtils.setField(payment, "id", 33L);
            return payment;
        });
    }

    @Test
    void supplierConfirmsPaymentAndCompletesOrder() throws Exception {
        OrderPayment payment = paidOrder();
        mockMvc.perform(post(PATH + "/confirm").header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.","error":null,
                        "result":{"orderId":10,"orderStatus":"COMPLETED","receiptStatus":"RECEIVED",
                        "receivedAt":"2026-12-01T12:00:00","loan":null}}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
        assertThat(order.getFullyPaidAt()).isEqualTo(LocalDateTime.now(clock));
        var receivedAt = payment.getReceivedAt();
        mockMvc.perform(post(PATH + "/confirm").header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        assertThat(payment.getReceivedAt()).isEqualTo(receivedAt);
    }

    @Test
    void reportingIsIdempotentAndCanBeFollowedByActualReceipt() throws Exception {
        OrderPayment payment = paidOrder();
        for (int attempt = 0; attempt < 2; attempt++) {
            mockMvc.perform(post(PATH + "/not-received").header("Authorization", token("COMPANY", 2, 300)))
                    .andExpect(status().isOk()).andExpect(content().json("""
                            {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.","error":null,
                            "result":{"orderId":10,"orderStatus":"PAID","receiptStatus":"NOT_RECEIVED"}}
                            """, org.springframework.test.json.JsonCompareMode.STRICT));
        }
        verifyNoInteractions(loans);
        assertThat(payment.getReceivedAt()).isNull();
        assertThat(order.getFullyPaidAt()).isNull();
        mockMvc.perform(post(PATH + "/confirm").header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.receiptStatus").value("RECEIVED"));
    }

    @Test
    void runningLoanIsRepaidFromThePaymentOnConfirmation() throws Exception {
        OrderPayment payment = paidOrder();
        var limit = mock(wonit.chainone.backend.domain.credit.entity.CreditLimit.class);
        when(limit.getUsedAmount()).thenReturn(new BigDecimal("1000"));
        var loan = mock(wonit.chainone.backend.domain.loan.entity.Loan.class);
        when(loan.getId()).thenReturn(7L);
        when(loan.getLoanAmount()).thenReturn(new BigDecimal("800"));
        when(loan.getCreditLimit()).thenReturn(limit);
        when(loan.getOrder()).thenReturn(order);
        when(loan.getStatus()).thenReturn(LoanStatus.REPAID);
        when(loans.findByOrderIdAndStatusIn(any(), any())).thenReturn(java.util.List.of(loan));
        mockMvc.perform(post(PATH + "/confirm").header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.orderStatus").value("COMPLETED"))
                .andExpect(jsonPath("$.result.loan.loanId").value(7))
                .andExpect(jsonPath("$.result.loan.status").value("REPAID"));
        verify(loan).repay();
        verify(limit).release(new BigDecimal("800"));
        verify(repayments).save(any());
        assertThat(payment.getReceiptStatus()).isEqualTo(ReceiptStatus.RECEIVED);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/confirm", "/not-received"})
    void supplierActionsRequirePaidStateAndValidPayment(String suffix) throws Exception {
        mockMvc.perform(post(PATH + suffix).header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        paidOrder();
        when(payments.findFirstByOrderIdOrderByIdDesc(10L)).thenReturn(Optional.empty());
        mockMvc.perform(post(PATH + suffix).header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_STATE_CONFLICT"));
        var payment = paidOrder();
        ReflectionTestUtils.setField(payment, "paymentAmount", BigDecimal.ONE);
        mockMvc.perform(post(PATH + suffix).header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_STATE_CONFLICT"));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/confirm", "/not-received"})
    void buyerAndUnrelatedCompanyCannotConfirmOrReport(String suffix) throws Exception {
        var payment = paidOrder();
        for (long id : new long[] {1, 3}) {
            mockMvc.perform(post(PATH + suffix).header("Authorization", token("COMPANY", id, 300)))
                    .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        }
        assertThat(payment.getReceiptStatus()).isEqualTo(ReceiptStatus.PENDING);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/confirm", "/not-received"})
    void confirmedPaymentCannotBeChangedEvenIfLegacyOrderStillSaysPaid(String suffix) throws Exception {
        var payment = paidOrder();
        payment.confirmReceipt(LocalDateTime.now(clock).minusDays(1));
        mockMvc.perform(post(PATH + suffix).header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("PAYMENT_STATE_CONFLICT"));
        assertThat(payment.getReceivedAt()).isEqualTo(LocalDateTime.now(clock).minusDays(1));
    }

    @ParameterizedTest
    @ValueSource(strings = {"/confirm", "/not-received"})
    void supplierActionsUseDocumentedAuthenticationAndNotFoundCodes(String suffix) throws Exception {
        mockMvc.perform(post(PATH + suffix)).andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
        mockMvc.perform(post(PATH + suffix).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        mockMvc.perform(post(PATH + suffix).header("Authorization", token("COMPANY", 2, -300)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
        mockMvc.perform(post(PATH + suffix).header("Authorization", token("EMPLOYEE", 2, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(orders, payments, loans);
        when(orders.findByIdForUpdate(10L)).thenReturn(Optional.empty());
        mockMvc.perform(post(PATH + suffix).header("Authorization", token("COMPANY", 2, 300)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    private OrderPayment paidOrder() {
        ReflectionTestUtils.setField(order, "orderStatus", "PAID");
        OrderPayment payment = OrderPayment.builder().order(order).paymentAmount(order.getOrderAmount())
                .receiptStatus(ReceiptStatus.PENDING).build();
        when(payments.findFirstByOrderIdOrderByIdDesc(10L)).thenReturn(Optional.of(payment));
        return payment;
    }

    @Test
    void buyerRegistersFullAmountWithoutBodyEvenWhenPastDeadline() throws Exception {
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 1, 300)))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.","error":null,
                        "result":{"orderId":10,"orderStatus":"PAID","orderPaymentId":33,"paymentDate":"2026-12-01",
                        "paymentAmount":720000000,"receiptStatus":"PENDING"}}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
        var captor = org.mockito.ArgumentCaptor.forClass(OrderPayment.class);
        verify(payments).saveAndFlush(captor.capture());
        assertThat(captor.getValue().getRegisteredAt()).isEqualTo(LocalDateTime.of(2026, 12, 1, 12, 0));
        assertThat(captor.getValue().getReceivedAt()).isNull();
    }

    @Test
    void duplicateRegistrationDoesNotCreateAnotherPayment() throws Exception {
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 1, 300))).andExpect(status().isOk());
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 1, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        verify(payments, times(1)).saveAndFlush(any());
    }

    @ParameterizedTest
    @ValueSource(longs = {2, 3})
    void supplierAndUnrelatedCompanyCannotRegister(long companyId) throws Exception {
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", companyId, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(payments);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"PENDING", "ACCEPTED", "DELIVERED", "PAID", "COMPLETED", "REJECTED", "CANCELED"})
    void onlyReceivedOrderCanBePaid(String state) throws Exception {
        ReflectionTestUtils.setField(order, "orderStatus", state);
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 1, 300)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        verifyNoInteractions(payments);
    }

    @Test
    void missingOrderUsesExistingNotFoundCode() throws Exception {
        when(orders.findByIdForUpdate(10L)).thenReturn(Optional.empty());
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 1, 300)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
    }

    @Test
    void authenticationErrorsUseDocumentedCodes() throws Exception {
        mockMvc.perform(post(PATH)).andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
        mockMvc.perform(post(PATH).header("Authorization", "Bearer invalid"))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 1, -300)))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
        mockMvc.perform(post(PATH).header("Authorization", token("EMPLOYEE", 1, 300)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(orders, payments);
    }

    @Test
    void storageErrorsUseServerCode() throws Exception {
        doThrow(new IllegalStateException()).when(payments).saveAndFlush(any());
        mockMvc.perform(post(PATH).header("Authorization", token("COMPANY", 1, 300)))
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
