package wonit.chainone.backend.domain.order.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import wonit.chainone.backend.BackendApplication;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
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
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderPaymentConcurrencyTest {
    @MockitoSpyBean OrderRepository orders;
    @Autowired OrderPaymentRepository payments;
    @Autowired CompanyRepository companies;
    @Autowired OrderPaymentService service;
    @Autowired Clock clock;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void concurrentRegistrationsPersistOnlyOneFullPayment() throws Exception {
        var transaction = new TransactionTemplate(transactionManager);
        Seed seed = createSeed();
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        java.util.concurrent.Callable<String> request = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent test did not start");
            }
            try {
                return service.registerPayment(seed.buyerId(), seed.orderId()).orderStatus();
            } catch (GeneralException exception) {
                return exception.getErrorCode().getCode();
            }
        };
        try {
            var first = executor.submit(request);
            var second = executor.submit(request);
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            assertThat(List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS)))
                    .containsExactlyInAnyOrder("PAID", "ORDER_STATUS_CONFLICT");
            transaction.executeWithoutResult(status -> {
                assertThat(orders.findById(seed.orderId()).orElseThrow().getOrderStatus()).isEqualTo("PAID");
                var stored = payments.findFirstByOrderIdOrderByIdDesc(seed.orderId()).orElseThrow();
                assertThat(payments.findAll()).filteredOn(payment -> payment.getOrder().getId().equals(seed.orderId()))
                        .hasSize(1);
                assertThat(stored.getPaymentAmount()).isEqualByComparingTo("720000000");
                assertThat(stored.getReceiptStatus()).isEqualTo(ReceiptStatus.PENDING);
                assertThat(stored.getRegisteredAt()).isEqualTo(LocalDateTime.now(clock));
                assertThat(stored.getPaymentDate()).isEqualTo(LocalDateTime.now(clock).toLocalDate());
                assertThat(stored.getReceivedAt()).isNull();
            });
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
            removeSeed(seed);
        }
    }

    @ParameterizedTest
    @ValueSource(booleans = {false, true})
    void concurrentReceiptAndReportCannotUndoCompletion(boolean reportSecond) throws Exception {
        Seed seed = createSeed();
        service.registerPayment(seed.buyerId(), seed.orderId());
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> receiptAction(seed, false, ready, start));
            var second = executor.submit(() -> receiptAction(seed, reportSecond, ready, start));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            var results = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertThat(results).contains("COMPLETED");
            if (!reportSecond) {
                assertThat(results).containsExactlyInAnyOrder("COMPLETED", "ORDER_STATUS_CONFLICT");
            }
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                var order = orders.findById(seed.orderId()).orElseThrow();
                var payment = payments.findFirstByOrderIdOrderByIdDesc(seed.orderId()).orElseThrow();
                assertThat(order.getOrderStatus()).isEqualTo("COMPLETED");
                assertThat(payment.getReceiptStatus()).isEqualTo(ReceiptStatus.RECEIVED);
                assertThat(order.getFullyPaidAt()).isEqualTo(payment.getReceivedAt()).isNotNull();
            });
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
            removeSeed(seed);
        }
    }

    @Test
    void failedReceiptRollsBackOrderAndPaymentTogether() {
        Seed seed = createSeed();
        service.registerPayment(seed.buyerId(), seed.orderId());
        try {
            doThrow(new IllegalStateException("simulated storage error")).when(orders).flush();
            assertThatThrownBy(() -> service.confirmPayment(seed.supplierId(), seed.orderId()))
                    .isInstanceOf(IllegalStateException.class);
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                var order = orders.findById(seed.orderId()).orElseThrow();
                var payment = payments.findFirstByOrderIdOrderByIdDesc(seed.orderId()).orElseThrow();
                assertThat(order.getOrderStatus()).isEqualTo("PAID");
                assertThat(order.getFullyPaidAt()).isNull();
                assertThat(payment.getReceiptStatus()).isEqualTo(ReceiptStatus.PENDING);
                assertThat(payment.getReceivedAt()).isNull();
            });
        } finally {
            reset(orders);
            removeSeed(seed);
        }
    }

    private String receiptAction(Seed seed, boolean report, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent test did not start");
        }
        try {
            return report ? service.reportNotReceived(seed.supplierId(), seed.orderId()).orderStatus()
                    : service.confirmPayment(seed.supplierId(), seed.orderId()).orderStatus();
        } catch (GeneralException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    private Seed createSeed() {
        return new TransactionTemplate(transactionManager).execute(status -> {
            String prefix = "payment-" + UUID.randomUUID();
            var buyer = companies.save(company(prefix + "-buyer"));
            var supplier = companies.save(company(prefix + "-supplier"));
            var order = orders.saveAndFlush(Order.builder().orderNumber(prefix).buyer(buyer).supplier(supplier)
                    .itemName("지급 테스트").orderAmount(new BigDecimal("720000000")).orderStatus("RECEIVED").build());
            return new Seed(buyer.getId(), supplier.getId(), order.getId());
        });
    }

    private void removeSeed(Seed seed) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            payments.findFirstByOrderIdOrderByIdDesc(seed.orderId()).ifPresent(payments::delete);
            payments.flush();
            orders.deleteById(seed.orderId());
            orders.flush();
            companies.deleteAllById(List.of(seed.buyerId(), seed.supplierId()));
        });
    }

    private Company company(String name) {
        return Company.builder().companyName(name).loginId(name).businessNumber(name)
                .password("unused-in-test").status(CompanyStatus.APPROVED).build();
    }

    private record Seed(Long buyerId, Long supplierId, Long orderId) {}
}
