package wonit.chainone.backend.domain.order.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.test.util.ReflectionTestUtils;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.service.CurrentEmployeeProvider;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.repository.LoanQueryRepository;
import wonit.chainone.backend.domain.order.dto.response.OrderChainResponse;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderChainRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@ExtendWith(MockitoExtension.class)
class OrderChainServiceTest {
    @Mock OrderChainRepository orders;
    @Mock LoanQueryRepository loans;
    @Mock AlertRepository alerts;
    @Mock CompanyRepository companies;
    @Mock CurrentEmployeeProvider currentEmployee;

    OrderChainService service;
    Jwt jwt = mock(Jwt.class);
    Company hansung, ace, cheongun, dongjin, other;
    Order root, firstTier, secondTier, branch;

    @BeforeEach
    void setUp() {
        service = new OrderChainService(orders, loans, alerts, companies, currentEmployee);
        lenient().when(currentEmployee.require(jwt)).thenReturn(Employee.builder().build());
        hansung = company(1L, "한성모터스(주)");
        ace = company(2L, "에이스정밀(주)");
        cheongun = company(3L, "청운테크(주)");
        dongjin = company(4L, "동진산업(주)");
        other = company(5L, "대한부품(주)");
        List<Company> all = List.of(hansung, ace, cheongun, dongjin, other);
        // 체인 회사는 findAllById 한 번으로 읽는다. 요청된 id에 해당하는 회사만 돌려준다
        lenient().when(companies.findAllById(anyCollection())).thenAnswer(invocation -> {
            java.util.Collection<?> ids = invocation.getArgument(0);
            return all.stream().filter(company -> ids.contains(company.getId())).toList();
        });
        // 한성 → 에이스 → 청운 → 동진, 에이스 → 대한 (갈래)
        root = order(1001L, hansung, ace, "1000000000", null);
        firstTier = order(1002L, ace, cheongun, "300000000", root);
        secondTier = order(1003L, cheongun, dongjin, "100000000", firstTier);
        branch = order(1004L, ace, other, "200000000", root);
    }

    @Test
    void eachBranchBecomesSeparateChainWithTiersBalanceAndStages() {
        when(orders.findAccepted()).thenReturn(List.of(root, firstTier, secondTier, branch));
        Loan executed = loan(1L, root, "500000000", LoanStatus.EXECUTED);
        Loan overdue = loan(7L, secondTier, "80000000", LoanStatus.OVERDUE);
        Loan requested = loan(8L, secondTier, "10000000", LoanStatus.REQUESTED);
        when(loans.findByOrderIds(anyCollection())).thenReturn(List.of(executed, overdue, requested));
        when(loans.sumRepaidPrincipalByLoanIds(anyCollection())).thenReturn(List.<Object[]>of(
                new Object[]{1L, new BigDecimal("100000000")}));
        when(alerts.findActiveByCompanyIds(anyCollection(), any(LocalDateTime.class))).thenReturn(List.of(
                alert(cheongun, "45"), alert(dongjin, "52"), alert(dongjin, "30")));

        List<OrderChainResponse> result = service.chains(null, null, jwt);

        assertEquals(2, result.size());
        OrderChainResponse main = result.getFirst();
        assertEquals(1001L, main.rootOrderId());
        assertEquals(1003L, leafOrderId(main));
        assertEquals("한성모터스(주)", main.rootCompanyName());
        assertEquals(new BigDecimal("1000000000"), main.orderTotal());
        // (5억 - 1억 상환) + 연체 8천만, 승인 대기(REQUESTED)는 빼고 계산
        assertEquals(new BigDecimal("480000000"), main.loanBalance());
        assertEquals(List.of("시작 기업", "1차", "2차", "3차"),
                main.nodes().stream().map(OrderChainResponse.Node::tier).toList());
        assertEquals(List.of("정상", "정상", "관심", "주의"),
                main.nodes().stream().map(OrderChainResponse.Node::alertStage).toList());
        assertEquals(List.of(1001L, 1002L, 1003L),
                main.orders().stream().map(OrderChainResponse.ChainOrder::orderId).toList());
        assertNull(main.orders().get(1).loan());
        assertEquals(8L, main.orders().get(2).loan().loanId());

        OrderChainResponse branched = result.get(1);
        assertEquals(1001L, branched.rootOrderId());
        assertEquals(1004L, leafOrderId(branched));
        assertEquals(List.of("한성모터스(주)", "에이스정밀(주)", "대한부품(주)"),
                branched.nodes().stream().map(OrderChainResponse.Node::companyName).toList());
    }

    @Test
    void companyNamesMustAllBeInChain() {
        when(orders.findAccepted()).thenReturn(List.of(root, firstTier, secondTier, branch));
        stubEmptyLoansAndAlerts();

        List<OrderChainResponse> result = service.chains(List.of("에이스정밀(주)", " 동진산업(주) "), null, jwt);

        assertEquals(List.of(1003L), result.stream().map(OrderChainServiceTest::leafOrderId).toList());
    }

    @Test
    void tierFiltersSearchedCompanyPosition() {
        when(orders.findAccepted()).thenReturn(List.of(root, firstTier, secondTier, branch));
        stubEmptyLoansAndAlerts();

        assertEquals(2, service.chains(List.of("에이스정밀(주)"), "1차", jwt).size());
        assertEquals(List.of(1003L), service.chains(List.of("동진산업(주)"), "3차", jwt).stream()
                .map(OrderChainServiceTest::leafOrderId).toList());
        assertEquals(List.of(1003L), service.chains(null, "3차", jwt).stream()
                .map(OrderChainServiceTest::leafOrderId).toList());
    }

    @Test
    void noMatchingChainSkipsLoanAndAlertLookup() {
        when(orders.findAccepted()).thenReturn(List.of(root, firstTier));

        assertEquals(List.of(), service.chains(List.of("없는기업"), null, jwt));
        verifyNoInteractions(loans, alerts);
    }

    @Test
    void invalidTierIsBadRequest() {
        GeneralException error = assertThrows(GeneralException.class,
                () -> service.chains(null, "4단계", jwt));
        assertEquals(GeneralErrorCode.INVALID_PARAMETER, error.getErrorCode());
        verifyNoInteractions(orders);
    }

    // 체인의 마지막 발주 (응답에서 leafOrderId를 뺐으므로 orders의 끝에서 꺼낸다)
    private static Long leafOrderId(OrderChainResponse chain) {
        return chain.orders().getLast().orderId();
    }

    private void stubEmptyLoansAndAlerts() {
        when(loans.findByOrderIds(anyCollection())).thenReturn(List.of());
        when(alerts.findActiveByCompanyIds(anyCollection(), any(LocalDateTime.class))).thenReturn(List.of());
    }

    private Company company(Long id, String name) {
        Company company = Company.builder().companyName(name).build();
        ReflectionTestUtils.setField(company, "id", id);
        return company;
    }

    private Order order(Long id, Company buyer, Company supplier, String amount, Order parent) {
        Order order = Order.builder().orderNumber("PO-" + id).buyer(buyer).supplier(supplier)
                .orderAmount(new BigDecimal(amount)).orderStatus("DELIVERED")
                .acceptedAt(LocalDateTime.of(2026, 11, 1, 9, 0)).parentOrder(parent).build();
        ReflectionTestUtils.setField(order, "id", id);
        return order;
    }

    private Loan loan(Long id, Order order, String amount, LoanStatus status) {
        Loan loan = mock(Loan.class);
        lenient().when(loan.getId()).thenReturn(id);
        lenient().when(loan.getOrderId()).thenReturn(order.getId());
        lenient().when(loan.getLoanAmount()).thenReturn(new BigDecimal(amount));
        lenient().when(loan.getStatus()).thenReturn(status);
        return loan;
    }

    private Alert alert(Company company, String score) {
        return Alert.builder().company(company).totalScore(new BigDecimal(score)).build();
    }
}
