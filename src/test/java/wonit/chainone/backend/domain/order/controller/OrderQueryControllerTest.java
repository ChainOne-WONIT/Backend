package wonit.chainone.backend.domain.order.controller;

import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.order.entity.Delivery;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.DeliveryRepository;
import wonit.chainone.backend.domain.order.repository.OrderPaymentRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.order.service.OrderQueryService;
import wonit.chainone.backend.global.handler.GlobalExceptionHandler;
import wonit.chainone.backend.global.security.JwtTokenProvider;
import wonit.chainone.backend.global.security.SecurityConfig;

@WebMvcTest(controllers = OrderQueryController.class)
@ContextConfiguration(classes = OrderQueryControllerTest.TestApplication.class)
@Import({OrderQueryController.class, OrderQueryService.class, SecurityConfig.class, GlobalExceptionHandler.class})
@TestPropertySource(properties = "auth.jwt.secret=a-32-byte-or-longer-test-secret-value")
class OrderQueryControllerTest {
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderDecisionService orderDecisionService;
    @Autowired MockMvc mockMvc;
    @Autowired JwtEncoder jwtEncoder;
    @MockitoBean OrderRepository orderRepository;
    @MockitoBean DeliveryRepository deliveryRepository;
    @MockitoBean OrderPaymentRepository orderPaymentRepository;
    @MockitoBean CompanyRepository companyRepository;
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderRegistrationService orderRegistrationService;
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderAcceptanceService orderAcceptanceService;
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderDeliveryService orderDeliveryService;
    @MockitoBean wonit.chainone.backend.domain.order.service.OrderPaymentService orderPaymentService;

    @BeforeEach
    void setUpCompanies() {
        Company buyer = Company.builder().companyName("구매 기업").build();
        Company supplier = Company.builder().companyName("공급 기업").build();
        ReflectionTestUtils.setField(buyer, "id", 1L);
        ReflectionTestUtils.setField(supplier, "id", 2L);
        org.mockito.Mockito.lenient().when(companyRepository.findById(1L)).thenReturn(Optional.of(buyer));
        org.mockito.Mockito.lenient().when(companyRepository.findById(2L)).thenReturn(Optional.of(supplier));
    }

    @Test
    void listUsesCompanyIdFromJwtAndReturnsTheRequestedPage() throws Exception {
        var page = PageRequest.of(1, 5, Sort.by(Sort.Direction.DESC, "createdAt", "id"));
        when(orderRepository.findCompanyOrders(2L, false, true, true, page))
                .thenReturn(List.of(order("PENDING")));

        mockMvc.perform(get("/api/v1/companies/orders").header(HttpHeaders.AUTHORIZATION, companyToken(2L))
                        .param("direction", "received").param("todo", "true").param("page", "1").param("size", "5"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result[0].id").value(10))
                .andExpect(jsonPath("$.result[0].orderNumber").value("PO-010"))
                .andExpect(jsonPath("$.result[0].direction").value("received"))
                .andExpect(jsonPath("$.result[0].counterpartyName").value("구매 기업"))
                .andExpect(jsonPath("$.result[0].todo").value("수락"));
    }

    @Test
    void detailIncludesTheCurrentDirectionAndRecordedDelivery() throws Exception {
        LocalDateTime registeredAt = LocalDateTime.of(2026, 11, 30, 10, 0);
        when(orderRepository.findByIdAndParticipantId(10L, 1L)).thenReturn(Optional.of(order("DELIVERED")));
        when(deliveryRepository.findFirstByOrderIdOrderByIdDesc(10L)).thenReturn(Optional.of(
                Delivery.builder().registeredAt(registeredAt).deliveryDate(registeredAt.toLocalDate()).build()));

        mockMvc.perform(get("/api/v1/companies/orders/10").header(HttpHeaders.AUTHORIZATION, companyToken(1L)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result.direction").value("sent"))
                .andExpect(jsonPath("$.result.receiverName").value("공급 기업"))
                .andExpect(jsonPath("$.result.todo").value("수령 확인"))
                .andExpect(jsonPath("$.result.deliveredAt").exists())
                .andExpect(jsonPath("$.result.history[0].action").value("납품 등록"));
    }

    @Test
    void absentOrUnrelatedOrderReturnsNotFound() throws Exception {
        mockMvc.perform(get("/api/v1/companies/orders/10").header(HttpHeaders.AUTHORIZATION, companyToken(3L)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("ORDER_NOT_FOUND"));
        verifyNoInteractions(deliveryRepository, orderPaymentRepository);
    }

    @Test
    void staffTokenCannotReadCorporateOrders() throws Exception {
        mockMvc.perform(get("/api/v1/companies/orders/10").header(HttpHeaders.AUTHORIZATION, token("EMPLOYEE", 1L, "REVIEWER")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("ACCESS_DENIED"));
        verifyNoInteractions(orderRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/companies/orders", "/api/v1/companies/orders/10"})
    void missingTokenReturnsTokenNotExist(String path) throws Exception {
        mockMvc.perform(get(path))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("TOKEN_NOT_EXIST"))
                .andExpect(jsonPath("$.result").value(nullValue()))
                .andExpect(jsonPath("$.error").value(nullValue()));
        verifyNoInteractions(orderRepository, deliveryRepository, orderPaymentRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/companies/orders", "/api/v1/companies/orders/10"})
    void expiredTokenReturnsTokenExpired(String path) throws Exception {
        Instant now = Instant.now();
        var claims = JwtClaimsSet.builder().subject("COMPANY:1")
                .claim("accountType", "COMPANY").claim("role", "COMPANY")
                .issuedAt(now.minusSeconds(600)).expiresAt(now.minusSeconds(300)).build();
        var header = JwsHeader.with(MacAlgorithm.HS256).build();
        String bearer = "Bearer " + jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("TOKEN_EXPIRED"))
                .andExpect(jsonPath("$.result").value(nullValue()))
                .andExpect(jsonPath("$.error").value(nullValue()));
        verifyNoInteractions(orderRepository, deliveryRepository, orderPaymentRepository);
    }

    @ParameterizedTest
    @ValueSource(strings = {"/api/v1/companies/orders", "/api/v1/companies/orders/10"})
    void invalidTokenStillReturnsTokenInvalid(String path) throws Exception {
        mockMvc.perform(get(path).header(HttpHeaders.AUTHORIZATION, "Bearer invalid"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.isSuccess").value(false))
                .andExpect(jsonPath("$.code").value("TOKEN_INVALID"))
                .andExpect(jsonPath("$.result").value(nullValue()))
                .andExpect(jsonPath("$.error").value(nullValue()));
        verifyNoInteractions(orderRepository, deliveryRepository, orderPaymentRepository);
    }

    @Test
    void malformedQueryAndPathReturnBadRequest() throws Exception {
        String bearer = companyToken(1L);
        mockMvc.perform(get("/api/v1/companies/orders").header(HttpHeaders.AUTHORIZATION, bearer).param("size", "0"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMON4000"));
        mockMvc.perform(get("/api/v1/companies/orders").header(HttpHeaders.AUTHORIZATION, bearer).param("direction", "other"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(get("/api/v1/companies/orders/not-a-number").header(HttpHeaders.AUTHORIZATION, bearer))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(orderRepository);
    }

    private String companyToken(Long companyId) {
        return token("COMPANY", companyId, "COMPANY");
    }

    private String token(String accountType, Long id, String role) {
        return "Bearer " + new JwtTokenProvider(jwtEncoder, 60).createAccessToken(accountType, id, role);
    }

    private Order order(String status) {
        Company buyer = Company.builder().companyName("구매 기업").build();
        Company supplier = Company.builder().companyName("공급 기업").build();
        ReflectionTestUtils.setField(buyer, "id", 1L);
        ReflectionTestUtils.setField(supplier, "id", 2L);
        Order order = Order.builder().orderNumber("PO-010").itemName("부품").orderAmount(BigDecimal.TEN)
                .buyer(buyer).supplier(supplier).orderStatus(status).build();
        ReflectionTestUtils.setField(order, "id", 10L);
        return order;
    }

    @SpringBootConfiguration
    @EnableAutoConfiguration
    static class TestApplication {
    }
}
