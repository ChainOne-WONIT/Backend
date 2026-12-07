package wonit.chainone.backend.domain.order.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import java.time.Instant;
import java.time.LocalDateTime;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.*;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.order.service.OrderQueryService;
import wonit.chainone.backend.domain.order.service.OrderRegistrationService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(OrderQueryController.class)
@ContextConfiguration(classes = OrderQueryControllerTest.TestApplication.class)
@Import({OrderQueryController.class, OrderRegistrationService.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class OrderRegistrationControllerTest {
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderDecisionService orderDecisionService;
    private static final String BODY = """
            {"supplierId":2,"itemName":"도어 힌지","quantity":12000,"orderAmount":240000000,
             "deliveryDueDate":"2027-01-14","deliveryLocation":"화성 공장",
             "expectedPaymentDate":"2027-03-05","memo":"시제품 포함"}
            """;
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean CompanyRepository companyRepository;
    @MockitoBean OrderRepository orderRepository;
    @MockitoBean OrderQueryService orderQueryService;
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderAcceptanceService orderAcceptanceService;
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderDeliveryService orderDeliveryService;
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderPaymentService orderPaymentService;

    @BeforeEach
    void setUp() {
        var buyer = Company.builder().companyName("구매 기업").build();
        ReflectionTestUtils.setField(buyer, "id", 1L);
        var supplier = Company.builder().companyName("공급 기업").status(CompanyStatus.APPROVED).build();
        ReflectionTestUtils.setField(supplier, "id", 2L);
        when(companyRepository.getReferenceById(1L)).thenReturn(buyer);
        when(companyRepository.findById(2L)).thenReturn(Optional.of(supplier));
        when(orderRepository.save(any(Order.class))).thenAnswer(invocation -> {
            Order order = invocation.getArgument(0);
            ReflectionTestUtils.setField(order, "id", 2060L);
            ReflectionTestUtils.setField(order, "createdAt", LocalDateTime.of(2026, 12, 1, 10, 30));
            return order;
        });
    }

    @Test
    void explicitNullParentKeepsIndependentOrder() throws Exception {
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyWithParent(null)))
                .andExpect(status().isOk());
        var captor = org.mockito.ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getParentOrder()).isNull();
        verify(orderRepository, never()).findByIdForUpdate(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"ACCEPTED", "DELIVERED", "RECEIVED", "PAID", "COMPLETED"})
    void linksAcceptedReceivedOrderWithoutChangingItsState(String state) throws Exception {
        Order parent = parentOrder(state, 1L);
        when(orderRepository.findByIdForUpdate(1004L)).thenReturn(Optional.of(parent));
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyWithParent(1004L)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.result.orderStatus").value("PENDING"));
        var captor = org.mockito.ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(captor.capture());
        org.assertj.core.api.Assertions.assertThat(captor.getValue().getParentOrder()).isSameAs(parent);
        org.assertj.core.api.Assertions.assertThat(parent.getOrderStatus()).isEqualTo(state);
    }

    @Test
    void missingParentDoesNotCreateOrder() throws Exception {
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyWithParent(1004L)))
                .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        verify(orderRepository, never()).save(any());
    }

    @Test
    void cannotUseAnotherCompanysReceivedOrder() throws Exception {
        when(orderRepository.findByIdForUpdate(1004L)).thenReturn(Optional.of(parentOrder("ACCEPTED", 3L)));
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyWithParent(1004L)))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verify(orderRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(strings = {"PENDING", "REJECTED", "CANCELED", "CANCELLED", "UNKNOWN"})
    void parentMustHaveAnAcceptedState(String state) throws Exception {
        when(orderRepository.findByIdForUpdate(1004L)).thenReturn(Optional.of(parentOrder(state, 1L)));
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyWithParent(1004L)))
                .andExpect(status().isConflict()).andExpect(jsonPath("$.code").value("ORDER_STATUS_CONFLICT"));
        verify(orderRepository, never()).save(any());
    }

    @ParameterizedTest
    @ValueSource(longs = {0, -1})
    void parentIdMustBePositive(long id) throws Exception {
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(bodyWithParent(id)))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(orderRepository);
    }

    private String bodyWithParent(Long id) {
        return BODY.replace("\"supplierId\":2", "\"supplierId\":2,\"parentOrderId\":" + id);
    }

    private Order parentOrder(String state, Long supplierId) {
        var supplier = Company.builder().build();
        var buyer = Company.builder().build();
        ReflectionTestUtils.setField(supplier, "id", supplierId);
        ReflectionTestUtils.setField(buyer, "id", 9L);
        return Order.builder().buyer(buyer).supplier(supplier).orderStatus(state).build();
    }

    @Test
    void registersPendingOrderForJwtCompany() throws Exception {
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isOk()).andExpect(content().json("""
                        {"isSuccess":true,"code":"COMMON2000","message":"성공적으로 처리되었습니다.",
                         "result":{"orderId":2060,"orderNumber":"PO-2060","orderStatus":"PENDING",
                         "createdAt":"2026-12-01T10:30:00"},"error":null}
                        """, org.springframework.test.json.JsonCompareMode.STRICT));
        var captor = org.mockito.ArgumentCaptor.forClass(Order.class);
        verify(orderRepository).save(captor.capture());
        Order saved = captor.getValue();
        org.assertj.core.api.Assertions.assertThat(saved.getBuyerId()).isEqualTo(1L);
        org.assertj.core.api.Assertions.assertThat(saved.getOrderAmount()).isEqualByComparingTo("240000000");
        org.assertj.core.api.Assertions.assertThat(saved.getParentOrder()).isNull();
        verify(orderRepository).flush();
    }

    @ParameterizedTest
    @ValueSource(strings = {"2027-01-14", "2027-03-15"})
    void acceptsPaymentOnDeliveryAndAtSixtyDays(String date) throws Exception {
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY.replace("2027-03-05", date)))
                .andExpect(status().isOk());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "{}", "{\"quantity\":null}", "{\"quantity\":0}", "{\"quantity\":-1}",
            "{\"orderAmount\":0}", "{\"itemName\":\" \"}", "{\"deliveryLocation\":\"\"}",
            "{\"supplierId\":1}", "{\"expectedPaymentDate\":\"2027-03-16\"}",
            "{\"expectedPaymentDate\":\"2027-01-13\"}", "{\"deliveryDueDate\":\"invalid\"}",
            "{\"quantity\":0.001}", "{\"orderAmount\":100000000000000000}"
    })
    void invalidInputDoesNotSave(String override) throws Exception {
        var mapper = new tools.jackson.databind.json.JsonMapper();
        var body = (tools.jackson.databind.node.ObjectNode) mapper.readTree(BODY);
        if ("{}".equals(override)) {
            body.remove("supplierId");
        } else {
            var fields = mapper.readTree(override).properties();
            for (var field : fields) {
                body.set(field.getKey(), field.getValue());
            }
        }
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(body.toString()))
                .andExpect(status().isBadRequest()).andExpect(jsonPath("$.code").value("COMMON4000"));
        verifyNoInteractions(orderRepository);
    }

    @Test
    void unavailableSupplierReturnsNotFound() throws Exception {
        for (var supplier : java.util.List.of(Optional.<Company>empty(),
                Optional.of(Company.builder().status(CompanyStatus.PENDING).build()),
                Optional.of(Company.builder().status(CompanyStatus.REJECTED).build()))) {
            when(companyRepository.findById(2L)).thenReturn(supplier);
            mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                            .contentType(MediaType.APPLICATION_JSON).content(BODY))
                    .andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("USER_4041"));
        }
        verifyNoInteractions(orderRepository);
    }

    @Test
    void storageFailureReturnsServerError() throws Exception {
        doThrow(new IllegalStateException("storage failed")).when(orderRepository).flush();
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isInternalServerError()).andExpect(jsonPath("$.code").value("SERVER_5001"));
    }

    @Test
    void checksAuthenticationAndRole() throws Exception {
        mockMvc.perform(post("/api/v1/companies/orders").contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"));
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", "Bearer invalid")
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_INVALID"));
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("COMPANY", -300))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isUnauthorized()).andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"));
        mockMvc.perform(post("/api/v1/companies/orders").header("Authorization", token("EMPLOYEE", 300))
                        .contentType(MediaType.APPLICATION_JSON).content(BODY))
                .andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(orderRepository);
    }

    private String token(String type, long expiresInSeconds) {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject(type + ":1").claim("accountType", type).claim("role", type)
                .issuedAt(now.minusSeconds(600)).expiresAt(now.plusSeconds(expiresInSeconds)).build();
        return "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(
                JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
    }
}
