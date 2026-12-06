package wonit.chainone.backend.domain.company.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CompanyEvent;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.CompanyEventType;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;
import wonit.chainone.backend.domain.order.repository.OrderPaymentQueryRepository;

@DataJpaTest
@TestPropertySource(properties = {
        "DB_URL=jdbc:h2:mem:loanmonitoring;MODE=MySQL",
        "DB_USERNAME=sa",
        "DB_PASSWORD=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class LoanMonitoringRepositoryTest {
    @Autowired CompanyEventRepository events;
    @Autowired AlertRepository alerts;
    @Autowired OrderPaymentQueryRepository payments;
    @Autowired LoanRepository loans;
    @Autowired EntityManager entityManager;

    @Test
    void eventSearchFiltersByCompanyNameNewestFirst() {
        Company chungwoon = company("1000000000", "청운테크(주)");
        Company hansung = company("2000000000", "한성모터스(주)");
        Employee reviewer = employee();
        CompanyEvent older = persist(CompanyEvent.builder().company(chungwoon).employee(reviewer)
                .eventType(CompanyEventType.TAX_ARREARS).occurredOn(LocalDate.of(2026, 11, 1)).build());
        CompanyEvent newer = persist(CompanyEvent.builder().company(chungwoon).employee(reviewer)
                .eventType(CompanyEventType.CREDIT_RATING_DOWNGRADED).occurredOn(LocalDate.of(2026, 11, 8))
                .detail("BB → BB-").build());
        persist(CompanyEvent.builder().company(hansung).employee(reviewer)
                .eventType(CompanyEventType.MERGED).occurredOn(LocalDate.of(2026, 11, 2)).build());
        flushAndClear();

        List<CompanyEvent> result = events.search("청운");

        assertEquals(List.of(newer.getId(), older.getId()), result.stream().map(CompanyEvent::getId).toList());
        assertEquals("BB → BB-", result.getFirst().getDetail());
        assertEquals("이도윤", result.getFirst().getEmployee().getName());
        assertEquals(3, events.search(null).size());
    }

    @Test
    void activeAlertLookupSkipsEndedAndOrdersByScore() {
        Company company = company("1000000000", "동진산업(주)");
        persist(Alert.builder().company(company).totalScore(new BigDecimal("90"))
                .endAt(LocalDateTime.now().minusDays(1)).build());
        persist(Alert.builder().company(company).totalScore(new BigDecimal("40")).build());
        Alert highest = persist(Alert.builder().company(company).totalScore(new BigDecimal("62")).build());
        flushAndClear();

        List<Alert> active = alerts.findActiveByCompanyForUpdate(company.getId(), LocalDateTime.now(),
                PageRequest.of(0, 1));

        assertEquals(List.of(highest.getId()), active.stream().map(Alert::getId).toList());
        assertEquals("동진산업(주)", alerts.findWithCompanyById(highest.getId()).orElseThrow()
                .getCompany().getCompanyName());
        assertTrue(alerts.findWithCompanyById(999L).isEmpty());
    }

    @Test
    void paymentSearchFiltersByReceiptStatusAndEitherPartyName() {
        Company buyer = company("1000000000", "청운테크(주)");
        Company supplier = company("2000000000", "동진산업(주)");
        Company other = company("3000000000", "한성모터스(주)");
        Order late = order("PO-1", buyer, supplier, LocalDate.of(2026, 11, 5));
        Order early = order("PO-2", buyer, supplier, LocalDate.of(2026, 11, 1));
        Order unrelated = order("PO-3", other, other, LocalDate.of(2026, 10, 1));
        OrderPayment latePayment = payment(late, ReceiptStatus.NOT_RECEIVED);
        OrderPayment earlyPayment = payment(early, ReceiptStatus.NOT_RECEIVED);
        payment(early, ReceiptStatus.RECEIVED);
        payment(unrelated, ReceiptStatus.NOT_RECEIVED);
        flushAndClear();

        List<OrderPayment> bySupplier = payments.search(ReceiptStatus.NOT_RECEIVED, "동진");
        List<OrderPayment> byBuyer = payments.search(ReceiptStatus.NOT_RECEIVED, "청운");

        assertEquals(List.of(earlyPayment.getId(), latePayment.getId()),
                bySupplier.stream().map(OrderPayment::getId).toList());
        assertEquals(2, byBuyer.size());
        assertEquals("청운테크(주)", bySupplier.getFirst().getOrder().getBuyer().getCompanyName());
        assertEquals(4, payments.search(null, null).size());
    }

    @Test
    void findForReviewFetchesOrderAndSupplier() {
        Company supplier = company("1000000000", "청운테크(주)");
        Company buyer = company("2000000000", "대한오토(주)");
        Account account = persist(Account.builder().company(supplier).bankCode("001").accountCode("123").build());
        CreditInfo creditInfo = persist(CreditInfo.builder().company(supplier).build());
        LimitApplication application = persist(LimitApplication.builder().supplierCompany(supplier)
                .buyerCompany(buyer).account(account).creditInfo(creditInfo)
                .status(LimitApplicationStatus.APPROVED).build());
        CreditLimit limit = persist(CreditLimit.builder().limitApplication(application)
                .approvedAmount(new BigDecimal("1000000000")).usedAmount(BigDecimal.ZERO)
                .startDate(LocalDate.now().minusDays(1)).endDate(LocalDate.now().plusYears(1)).build());
        Order order = order("PO-1", buyer, supplier, null);
        Loan loan = persist(Loan.builder().loanAmount(new BigDecimal("400000000")).order(order).creditLimit(limit)
                .status(LoanStatus.REQUESTED).reviewStatus(LoanReviewStatus.PENDING).build());
        flushAndClear();

        Loan found = loans.findForReview(loan.getId()).orElseThrow();

        assertEquals("청운테크(주)", found.getOrder().getSupplier().getCompanyName());
        assertTrue(loans.findForReview(999L).isEmpty());
    }

    private Company company(String businessNumber, String name) {
        return persist(Company.builder().businessNumber(businessNumber).loginId("login" + businessNumber)
                .password("hash").companyName(name).status(CompanyStatus.APPROVED).build());
    }

    private Employee employee() {
        return persist(Employee.builder().employeeNumber("E7").password("hash").name("이도윤")
                .role(EmployeeRole.REVIEWER).build());
    }

    private Order order(String number, Company buyer, Company supplier, LocalDate expectedPaymentDate) {
        return persist(Order.builder().orderNumber(number).buyer(buyer).supplier(supplier).itemName("표면 코팅")
                .orderAmount(new BigDecimal("90000000")).expectedPaymentDate(expectedPaymentDate).build());
    }

    private OrderPayment payment(Order order, ReceiptStatus status) {
        return persist(OrderPayment.builder().order(order).paymentAmount(new BigDecimal("90000000"))
                .receiptStatus(status).build());
    }

    private <T> T persist(T entity) {
        entityManager.persist(entity);
        return entity;
    }

    private void flushAndClear() {
        entityManager.flush();
        entityManager.clear();
    }
}
