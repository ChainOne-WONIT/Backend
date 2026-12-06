package wonit.chainone.backend.domain.order.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.entity.LoanRepayment;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.repository.LoanQueryRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.MessageLogRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;

@DataJpaTest
@TestPropertySource(properties = {
        "DB_URL=jdbc:h2:mem:bankcommon;MODE=MySQL",
        "DB_USERNAME=sa",
        "DB_PASSWORD=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class BankCommonRepositoryTest {
    @Autowired OrderChainRepository orders;
    @Autowired LoanQueryRepository loans;
    @Autowired AlertRepository alerts;
    @Autowired MessageLogRepository messageLogs;
    @Autowired EntityManager entityManager;

    @Test
    void chainLoanAlertAndMessageQueriesReturnExpectedRows() {
        Company buyer = company("1000000000", "buyer", "한성모터스(주)");
        Company supplier = company("2000000000", "supplier", "에이스정밀(주)");
        Employee employee = Employee.builder().employeeNumber("E1").name("김하늘").role(EmployeeRole.REVIEWER).build();
        entityManager.persist(employee);

        Order accepted = order("PO-1", buyer, supplier, LocalDateTime.now(), null);
        Order child = order("PO-2", supplier, buyer, LocalDateTime.now(), accepted);
        order("PO-3", buyer, supplier, null, null);

        Account account = Account.builder().company(supplier).bankCode("001").accountCode("123").build();
        CreditInfo creditInfo = CreditInfo.builder().company(supplier).build();
        entityManager.persist(account);
        entityManager.persist(creditInfo);
        LimitApplication application = LimitApplication.builder().supplierCompany(supplier).buyerCompany(buyer)
                .account(account).creditInfo(creditInfo).status(LimitApplicationStatus.APPROVED).build();
        entityManager.persist(application);
        CreditLimit limit = CreditLimit.builder().limitApplication(application)
                .approvedAmount(new BigDecimal("1000")).usedAmount(BigDecimal.ZERO)
                .startDate(LocalDate.now()).endDate(LocalDate.now().plusYears(1)).build();
        entityManager.persist(limit);
        Loan overdue = Loan.builder().loanAmount(new BigDecimal("500")).order(accepted).creditLimit(limit)
                .status(LoanStatus.OVERDUE).reviewStatus(LoanReviewStatus.APPROVED).build();
        Loan pending = Loan.builder().loanAmount(new BigDecimal("300")).order(accepted).creditLimit(limit)
                .status(LoanStatus.REQUESTED).reviewStatus(LoanReviewStatus.PENDING).build();
        entityManager.persist(overdue);
        entityManager.persist(pending);
        OrderPayment payment = OrderPayment.builder().order(accepted).paymentDate(LocalDate.now())
                .paymentAmount(new BigDecimal("150")).registeredAt(LocalDateTime.now())
                .receiptStatus(ReceiptStatus.RECEIVED).build();
        entityManager.persist(payment);
        entityManager.persist(LoanRepayment.builder().loan(overdue).orderPayment(payment)
                .principalAmount(new BigDecimal("100")).interestAmount(BigDecimal.ZERO)
                .repaidAt(LocalDateTime.now()).build());

        entityManager.persist(Alert.builder().company(supplier).totalScore(new BigDecimal("55")).build());
        entityManager.persist(Alert.builder().company(buyer).totalScore(new BigDecimal("70"))
                .endAt(LocalDateTime.now().minusDays(1)).build());

        Log notice = log(LogActionType.NOTICE, "공지 제목\n본문", employee);
        log(LogActionType.VIEW_EVALUATION, "LIMIT_REVIEW", employee);
        log(LogActionType.READ_MESSAGE, "notice-" + notice.getId(), employee);
        entityManager.flush();
        entityManager.clear();

        List<Order> chainOrders = orders.findAccepted();
        assertEquals(List.of("PO-1", "PO-2"), chainOrders.stream().map(Order::getOrderNumber).toList());
        assertEquals(accepted.getId(), chainOrders.get(1).getParentOrder().getId());
        assertEquals("에이스정밀(주)", chainOrders.getFirst().getSupplier().getCompanyName());

        assertEquals(List.of(pending.getId()), loans.findPendingApproval(PageRequest.of(0, 10)).stream()
                .map(Loan::getId).toList());
        assertEquals(List.of(overdue.getId()), loans.findByStatus(LoanStatus.OVERDUE, PageRequest.of(0, 10))
                .stream().map(Loan::getId).toList());
        assertTrue(loans.existsByIdAndStatus(overdue.getId(), LoanStatus.OVERDUE));
        assertFalse(loans.existsByIdAndStatus(pending.getId(), LoanStatus.OVERDUE));
        assertEquals(2, loans.findByOrderIds(List.of(accepted.getId(), child.getId())).size());
        Object[] repaid = loans.sumRepaidPrincipalByLoanIds(List.of(overdue.getId(), pending.getId())).getFirst();
        assertEquals(overdue.getId(), repaid[0]);
        assertEquals(0, new BigDecimal("100").compareTo((BigDecimal) repaid[1]));

        List<Alert> active = alerts.findActiveByCompanyIds(List.of(buyer.getId(), supplier.getId()),
                LocalDateTime.now());
        assertEquals(List.of(supplier.getId()), active.stream().map(a -> a.getCompany().getId()).toList());

        List<Log> notices = messageLogs.findNotices();
        assertEquals(List.of(notice.getId()), notices.stream().map(Log::getId).toList());
        assertEquals("김하늘", notices.getFirst().getEmployee().getName());
        assertTrue(messageLogs.existsNotice(notice.getId()));
        assertEquals(List.of("notice-" + notice.getId()), messageLogs.findReadMessageIds(employee.getId()));
        assertTrue(messageLogs.existsRead(employee.getId(), "notice-" + notice.getId()));
        assertFalse(messageLogs.existsRead(employee.getId(), "overdue-1"));
    }

    private Company company(String businessNumber, String loginId, String name) {
        Company company = Company.builder().businessNumber(businessNumber).loginId(loginId).password("hash")
                .companyName(name).status(CompanyStatus.APPROVED).build();
        entityManager.persist(company);
        return company;
    }

    private Order order(String number, Company buyer, Company supplier, LocalDateTime acceptedAt, Order parent) {
        Order order = Order.builder().orderNumber(number).buyer(buyer).supplier(supplier).itemName("부품")
                .orderAmount(new BigDecimal("1000")).orderStatus("ACCEPTED").acceptedAt(acceptedAt)
                .parentOrder(parent).build();
        entityManager.persist(order);
        return order;
    }

    private Log log(LogActionType type, String reason, Employee employee) {
        Log log = Log.builder().actionType(type).outcome(LogOutcome.SUCCESS).reason(reason).employee(employee).build();
        entityManager.persist(log);
        return log;
    }
}
