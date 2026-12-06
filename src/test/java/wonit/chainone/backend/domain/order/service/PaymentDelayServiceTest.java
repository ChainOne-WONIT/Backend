package wonit.chainone.backend.domain.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.order.dto.response.PaymentDelayResponse;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;
import wonit.chainone.backend.domain.order.repository.OrderPaymentQueryRepository;

@ExtendWith(MockitoExtension.class)
class PaymentDelayServiceTest {
    @Mock OrderPaymentQueryRepository payments;
    @Mock EmployeeResolver employeeResolver;
    @Mock CompanyRepository companies;

    @Test
    void paymentsMapOrderPartiesAndDelayDays() {
        PaymentDelayService service = new PaymentDelayService(payments, companies, employeeResolver);
        Company buyer = company(3L, "청운테크(주)");
        Company supplier = company(4L, "동진산업(주)");
        LocalDate expected = LocalDate.now().minusDays(18);
        Order order = Order.builder().orderNumber("PO-0994").buyer(buyer).supplier(supplier).itemName("표면 코팅")
                .orderAmount(new BigDecimal("90000000")).expectedPaymentDate(expected).build();
        ReflectionTestUtils.setField(order, "id", 994L);
        OrderPayment payment = OrderPayment.builder().order(order).paymentAmount(new BigDecimal("90000000"))
                .receiptStatus(ReceiptStatus.NOT_RECEIVED).build();
        ReflectionTestUtils.setField(payment, "id", 21L);
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject("EMPLOYEE:7").build();
        when(payments.search(ReceiptStatus.NOT_RECEIVED)).thenReturn(List.of(payment));
        when(companies.findAllById(java.util.Set.of(3L, 4L))).thenReturn(List.of(buyer, supplier));

        List<PaymentDelayResponse> result = service.payments(ReceiptStatus.NOT_RECEIVED, " ", jwt);

        assertEquals(List.of(new PaymentDelayResponse(21L, 994L, "PO-0994", "표면 코팅", 3L, "청운테크(주)",
                4L, "동진산업(주)", new BigDecimal("90000000"), expected, 18L, ReceiptStatus.NOT_RECEIVED)), result);
    }

    @Test
    void companyNameNarrowsTradeQueryToMatchingCompanies() {
        PaymentDelayService service = new PaymentDelayService(payments, companies, employeeResolver);
        Company buyer = company(3L, "청운테크(주)");
        Company supplier = company(4L, "동진산업(주)");
        Order order = Order.builder().orderNumber("PO-0994").buyer(buyer).supplier(supplier).itemName("표면 코팅")
                .orderAmount(new BigDecimal("90000000")).build();
        ReflectionTestUtils.setField(order, "id", 994L);
        OrderPayment payment = OrderPayment.builder().order(order).paymentAmount(new BigDecimal("90000000"))
                .receiptStatus(ReceiptStatus.NOT_RECEIVED).build();
        ReflectionTestUtils.setField(payment, "id", 21L);
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject("EMPLOYEE:7").build();
        when(companies.findIdsByCompanyNameContaining("청운")).thenReturn(List.of(3L));
        when(payments.searchByParties(ReceiptStatus.NOT_RECEIVED, List.of(3L))).thenReturn(List.of(payment));
        when(companies.findAllById(java.util.Set.of(3L, 4L))).thenReturn(List.of(buyer, supplier));

        List<PaymentDelayResponse> result = service.payments(ReceiptStatus.NOT_RECEIVED, " 청운 ", jwt);

        assertEquals(1, result.size());
        verify(payments, never()).search(any());
    }

    @Test
    void unmatchedCompanyNameSkipsTradeQuery() {
        PaymentDelayService service = new PaymentDelayService(payments, companies, employeeResolver);
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "HS256").subject("EMPLOYEE:7").build();
        when(companies.findIdsByCompanyNameContaining("없는회사")).thenReturn(List.of());

        assertEquals(List.of(), service.payments(ReceiptStatus.NOT_RECEIVED, "없는회사", jwt));
        verifyNoInteractions(payments);
    }

    @Test
    void delayDaysIsZeroBeforeDueAndNullWithoutDate() {
        LocalDate today = LocalDate.of(2026, 11, 23);
        assertEquals(18L, PaymentDelayService.delayDays(LocalDate.of(2026, 11, 5), today));
        assertEquals(0L, PaymentDelayService.delayDays(LocalDate.of(2026, 11, 30), today));
        assertNull(PaymentDelayService.delayDays(null, today));
    }

    private Company company(Long id, String name) {
        Company company = Company.builder().companyName(name).build();
        ReflectionTestUtils.setField(company, "id", id);
        return company;
    }
}
