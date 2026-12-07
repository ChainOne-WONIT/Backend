package wonit.chainone.backend.domain.order.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.EnumSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import wonit.chainone.backend.BackendApplication;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;
import wonit.chainone.backend.domain.order.service.OrderPaymentService;
import wonit.chainone.backend.global.exception.GeneralException;

@DataJpaTest
@ContextConfiguration(classes = BackendApplication.class)
@AutoConfigureTestDatabase(replace = NONE)
@Import({OrderPaymentService.class, wonit.chainone.backend.domain.loan.service.LoanAutoRepaymentService.class,
        OrderDeliveryRepositoryTest.TestClock.class,
        wonit.chainone.backend.TestTradeTransactionConfig.class})
class OrderPaymentRepositoryTest {
    @Autowired OrderRepository orders;
    @Autowired OrderPaymentRepository payments;
    @Autowired CompanyRepository companies;
    @Autowired OrderPaymentService service;
    @Autowired jakarta.persistence.EntityManager entityManager;
    @Autowired Clock clock;
    private Company buyer;
    private Company supplier;
    private Order order;

    @BeforeEach
    void setUp() {
        buyer = companies.save(company("payment-repo-buyer"));
        supplier = companies.save(company("payment-repo-supplier"));
        order = orders.saveAndFlush(Order.builder().buyer(buyer).supplier(supplier).orderNumber("payment-flow")
                .itemName("지급 테스트").orderAmount(new BigDecimal("1000")).orderStatus("RECEIVED").build());
    }

    @Test
    void reportingTwiceAndThenConfirmingPersistsFinalReceiptWithoutAddingAlerts() {
        var registration = service.registerPayment(buyer.getId(), order.getId());
        service.reportNotReceived(supplier.getId(), order.getId());
        service.reportNotReceived(supplier.getId(), order.getId());
        entityManager.clear();
        var payment = payments.findById(registration.orderPaymentId()).orElseThrow();
        assertThat(payment.getReceiptStatus()).isEqualTo(ReceiptStatus.NOT_RECEIVED);
        assertThat(payment.getReceivedAt()).isNull();
        assertThat(orders.findById(order.getId()).orElseThrow().getOrderStatus()).isEqualTo("PAID");
        var result = service.confirmPayment(supplier.getId(), order.getId());
        entityManager.clear();
        payment = payments.findById(registration.orderPaymentId()).orElseThrow();
        assertThat(payment.getReceiptStatus()).isEqualTo(ReceiptStatus.RECEIVED);
        assertThat(payment.getReceivedAt()).isEqualTo(result.receivedAt());
        var completed = orders.findById(order.getId()).orElseThrow();
        assertThat(completed.getOrderStatus()).isEqualTo("COMPLETED");
        assertThat(completed.getFullyPaidAt()).isEqualTo(result.receivedAt());
        assertThat(result.loan()).isNull();
        assertThat(entityManager.createQuery("select count(a) from Alert a", Long.class).getSingleResult()).isZero();
        assertThat(entityManager.createQuery("select count(r) from LoanRepayment r", Long.class).getSingleResult()).isZero();
    }

    @ParameterizedTest
    @EnumSource(LoanStatus.class)
    void confirmingPaymentRepaysRunningLoansFromThePayment(LoanStatus loanStatus) {
        var registration = service.registerPayment(buyer.getId(), order.getId());
        Loan loan = saveLoan(loanStatus);
        BigDecimal usedBefore = loan.getCreditLimit().getUsedAmount();
        boolean running = loanStatus == LoanStatus.EXECUTED || loanStatus == LoanStatus.OVERDUE;
        var result = service.confirmPayment(supplier.getId(), order.getId());
        assertThat(order.getOrderStatus()).isEqualTo("COMPLETED");
        assertThat(payments.findById(registration.orderPaymentId()).orElseThrow().getReceiptStatus())
                .isEqualTo(ReceiptStatus.RECEIVED);
        if (running) {
            assertThat(result.loan().loanId()).isEqualTo(loan.getId());
            assertThat(loan.getStatus()).isEqualTo(LoanStatus.REPAID);
            assertThat(loan.getCreditLimit().getUsedAmount())
                    .isEqualByComparingTo(usedBefore.subtract(loan.getLoanAmount().min(usedBefore)));
            assertThat(entityManager.createQuery("select count(r) from LoanRepayment r", Long.class).getSingleResult()).isOne();
        } else {
            assertThat(result.loan()).isNull();
            assertThat(loan.getStatus()).isEqualTo(loanStatus);
            assertThat(loan.getCreditLimit().getUsedAmount()).isEqualByComparingTo(usedBefore);
            assertThat(entityManager.createQuery("select count(r) from LoanRepayment r", Long.class).getSingleResult()).isZero();
        }
    }

    private Loan saveLoan(LoanStatus status) {
        var account = Account.builder().company(supplier).bankCode("test").accountCode("test-account").build();
        entityManager.persist(account);
        var creditInfo = CreditInfo.builder().company(supplier).build();
        entityManager.persist(creditInfo);
        var application = LimitApplication.builder().supplierCompany(supplier).buyerCompany(buyer)
                .account(account).creditInfo(creditInfo).status(LimitApplicationStatus.APPROVED).build();
        entityManager.persist(application);
        var today = LocalDateTime.now(clock).toLocalDate();
        var limit = CreditLimit.builder().limitApplication(application).approvedAmount(new BigDecimal("1000"))
                .usedAmount(status == LoanStatus.REPAID ? BigDecimal.ZERO : BigDecimal.TEN)
                .startDate(today).endDate(today.plusYears(1)).build();
        entityManager.persist(limit);
        var loan = Loan.builder().order(order).creditLimit(limit).loanAmount(BigDecimal.TEN).status(status)
                .reviewStatus(LoanReviewStatus.APPROVED).build();
        entityManager.persist(loan);
        entityManager.flush();
        return loan;
    }

    private Company company(String name) {
        return Company.builder().companyName(name).loginId(name).businessNumber(name)
                .password("unused-in-test").status(CompanyStatus.APPROVED).build();
    }
}
