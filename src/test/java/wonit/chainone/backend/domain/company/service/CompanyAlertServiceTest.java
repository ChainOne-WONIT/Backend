package wonit.chainone.backend.domain.company.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.dto.response.CompanyAlertResponse;
import wonit.chainone.backend.domain.company.dto.response.CompanyAlertResponse.AlertItem;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderCounterpartyRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;

@ExtendWith(MockitoExtension.class)
class CompanyAlertServiceTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 0);

    @Mock OrderCounterpartyRepository orders;
    @Mock AlertRepository alerts;
    @Mock CompanyTermRepository companyTerms;

    CompanyAlertService service;
    Company me;
    Company dongjin;
    Company cheongun;

    @BeforeEach
    void setUp() {
        service = new CompanyAlertService(orders, alerts, companyTerms);
        me = company(1L, "한성모터스(주)");
        dongjin = company(2L, "동진산업(주)");
        cheongun = company(3L, "청운테크(주)");
    }

    @Test
    void splitsCurrentAndResolvedAlertsOfDirectCounterparties() {
        when(orders.findCounterpartyIds(1L, CompanyAlertService.EXCLUDED_ORDER_STATUSES))
                .thenReturn(List.of(2L, 3L));
        when(alerts.findCurrentByCompanies(List.of(2L, 3L), NOW)).thenReturn(List.of(
                alert(5L, dongjin, "52", "상환 지연 12일 (+20)\n발주 급감, 전월 대비 -45% (+20)", null)));
        when(alerts.findResolvedByCompanies(List.of(2L, 3L), NOW.minusDays(30), NOW)).thenReturn(List.of(
                alert(3L, cheongun, "41", "지급 지연이 해소되었습니다.", LocalDateTime.of(2026, 11, 10, 0, 0))));
        when(companyTerms.findAgreedByCompanies(List.of(2L, 3L)))
                .thenReturn(List.of(consent(dongjin, "FINANCIAL_INFO", "금융거래정보 제공 동의")));
        when(orders.findWithCounterparties(1L, List.of(2L, 3L), CompanyAlertService.IN_PROGRESS_ORDER_STATUSES))
                .thenReturn(List.of(order(me, dongjin, "720000000")));

        CompanyAlertResponse response = service.alerts(1L, NOW);

        assertEquals(1, response.current().size());
        AlertItem current = response.current().get(0);
        assertEquals(5L, current.alertId());
        assertEquals("동진산업(주)", current.companyName());
        assertEquals("주의", current.stage());
        assertEquals(List.of("상환 지연 12일 (+20)", "발주 급감, 전월 대비 -45% (+20)"), current.reasons());
        assertEquals("진행 중인 발주 1건 7억 2,000만 원", current.impact());
        assertNull(current.endAt());

        AlertItem resolved = response.resolved().get(0);
        assertEquals("주의", resolved.stage());
        assertEquals(List.of("지급 지연이 해소되었습니다."), resolved.reasons());
        assertNull(resolved.impact());
        assertEquals(LocalDateTime.of(2026, 11, 10, 0, 0), resolved.endAt());
    }

    @Test
    void impactCountsOrdersInBothDirectionsPerCounterparty() {
        when(orders.findCounterpartyIds(1L, CompanyAlertService.EXCLUDED_ORDER_STATUSES))
                .thenReturn(List.of(2L, 3L));
        when(alerts.findCurrentByCompanies(List.of(2L, 3L), NOW)).thenReturn(List.of(
                alert(5L, dongjin, "75", null, null), alert(6L, cheongun, "40", null, null)));
        when(alerts.findResolvedByCompanies(any(), any(), any())).thenReturn(List.of());
        when(companyTerms.findAgreedByCompanies(any())).thenReturn(List.of());
        when(orders.findWithCounterparties(1L, List.of(2L, 3L), CompanyAlertService.IN_PROGRESS_ORDER_STATUSES))
                .thenReturn(List.of(order(me, dongjin, "100000000"), order(dongjin, me, "50000000")));

        CompanyAlertResponse response = service.alerts(1L, NOW);

        assertEquals("위험", response.current().get(0).stage());
        assertEquals("진행 중인 발주 2건 1억 5,000만 원", response.current().get(0).impact());
        assertTrue(response.current().get(0).reasons().isEmpty());
        assertNull(response.current().get(1).impact());
    }

    @Test
    void hidesRepaymentAndEventReasonsWithoutConsent() {
        String reasons = "상환 지연 12일 (+20)\n이벤트: 체납 (2026-11-20)\n대금 지급 지연 5일 (+10)";

        assertEquals(List.of("대금 지급 지연 5일 (+10)"),
                CompanyAlertService.visibleReasons(reasons, Set.of()));
        assertEquals(List.of("상환 지연 12일 (+20)", "대금 지급 지연 5일 (+10)"),
                CompanyAlertService.visibleReasons(reasons, Set.of("FINANCIAL_INFO")));
        assertEquals(List.of("이벤트: 체납 (2026-11-20)", "대금 지급 지연 5일 (+10)"),
                CompanyAlertService.visibleReasons(reasons, Set.of("CREDIT_INFO")));
    }

    @Test
    void hidesAiScoreReasonFromCounterparties() {
        String reasons = "AI 위험 평가 73점\n대금 지급 지연 5일 (+10)";

        assertEquals(List.of("대금 지급 지연 5일 (+10)"),
                CompanyAlertService.visibleReasons(reasons, Set.of("FINANCIAL_INFO", "CREDIT_INFO")));
    }

    @Test
    void consentWithoutTypeCodeIsReadFromTermTitle() {
        when(orders.findCounterpartyIds(1L, CompanyAlertService.EXCLUDED_ORDER_STATUSES)).thenReturn(List.of(2L));
        when(alerts.findCurrentByCompanies(List.of(2L), NOW)).thenReturn(List.of());
        when(alerts.findResolvedByCompanies(any(), any(), any())).thenReturn(List.of(
                alert(4L, dongjin, "30", "이벤트: 신용등급 하락 (2026-11-01)", NOW.minusDays(2))));
        when(companyTerms.findAgreedByCompanies(List.of(2L)))
                .thenReturn(List.of(consent(dongjin, "OPTIONAL", "신용정보 제공 동의")));

        CompanyAlertResponse response = service.alerts(1L, NOW);

        assertEquals(List.of("이벤트: 신용등급 하락 (2026-11-01)"), response.resolved().get(0).reasons());
        assertEquals("안정", response.resolved().get(0).stage());
    }

    @Test
    void noCounterpartyReturnsEmptyLists() {
        when(orders.findCounterpartyIds(1L, CompanyAlertService.EXCLUDED_ORDER_STATUSES)).thenReturn(List.of());

        CompanyAlertResponse response = service.alerts(1L, NOW);

        assertTrue(response.current().isEmpty());
        assertTrue(response.resolved().isEmpty());
        verifyNoInteractions(alerts, companyTerms);
    }

    @Test
    void ownCompanyIsNotTreatedAsCounterparty() {
        when(orders.findCounterpartyIds(1L, CompanyAlertService.EXCLUDED_ORDER_STATUSES)).thenReturn(List.of(1L, 2L));
        when(alerts.findCurrentByCompanies(List.of(2L), NOW)).thenReturn(List.of());
        when(alerts.findResolvedByCompanies(any(), any(), any())).thenReturn(List.of());
        when(companyTerms.findAgreedByCompanies(any())).thenReturn(List.of());

        service.alerts(1L, NOW);

        verify(alerts).findCurrentByCompanies(List.of(2L), NOW);
    }

    @Test
    void formatsWonInKoreanUnits() {
        assertEquals("7억 2,000만 원", CompanyAlertService.formatWon(new BigDecimal("720000000")));
        assertEquals("5,000만 원", CompanyAlertService.formatWon(new BigDecimal("50000000")));
        assertEquals("12억 원", CompanyAlertService.formatWon(new BigDecimal("1200000000")));
        assertEquals("1억 2,345만 6,789 원", CompanyAlertService.formatWon(new BigDecimal("123456789.50")));
        assertEquals("0 원", CompanyAlertService.formatWon(BigDecimal.ZERO));
    }

    private static Company company(Long id, String name) {
        Company company = Company.builder().companyName(name).build();
        ReflectionTestUtils.setField(company, "id", id);
        return company;
    }

    private static Alert alert(Long id, Company company, String score, String reasons, LocalDateTime endAt) {
        Alert alert = Alert.builder().company(company).totalScore(new BigDecimal(score))
                .reasons(reasons).endAt(endAt).build();
        ReflectionTestUtils.setField(alert, "id", id);
        return alert;
    }

    private static CompanyTerm consent(Company company, String type, String title) {
        Term term = Term.builder().termType(type).version("1").termTitle(title).active(true).required(false).build();
        return CompanyTerm.builder().company(company).term(term).agreed(true).build();
    }

    private static Order order(Company buyer, Company supplier, String amount) {
        return Order.builder().orderNumber("PO").buyer(buyer).supplier(supplier).itemName("부품")
                .orderAmount(new BigDecimal(amount)).orderStatus("ACCEPTED").build();
    }
}
