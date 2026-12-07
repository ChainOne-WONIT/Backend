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
import java.util.concurrent.Callable;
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
import wonit.chainone.backend.domain.order.entity.Delivery;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.service.OrderDeliveryService;
import wonit.chainone.backend.global.exception.GeneralException;

@DataJpaTest
@ContextConfiguration(classes = BackendApplication.class)
@AutoConfigureTestDatabase(replace = NONE)
@Import({OrderDeliveryService.class, OrderDeliveryRepositoryTest.TestClock.class,
        wonit.chainone.backend.TestTradeTransactionConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderDeliveryConcurrencyTest {
    @MockitoSpyBean OrderRepository orders;
    @Autowired DeliveryRepository deliveries;
    @Autowired CompanyRepository companies;
    @Autowired OrderDeliveryService service;
    @Autowired Clock clock;
    @Autowired PlatformTransactionManager transactionManager;

    @ParameterizedTest
    @ValueSource(strings = {"register", "confirm", "manual-auto"})
    void concurrentRequestsApplyExactlyOneTransition(String operation) throws Exception {
        Seed seed = createSeed(!"register".equals(operation));
        try {
            var results = runTogether(
                    () -> perform(operation, seed, false),
                    () -> perform(operation, seed, "manual-auto".equals(operation)));
            assertThat(results.stream().filter("SUCCESS"::equals).count()).isEqualTo(1);
            assertThat(results).allMatch(result -> List.of("SUCCESS", "SKIPPED", "ORDER_STATUS_CONFLICT").contains(result));
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                Order stored = orders.findById(seed.orderId()).orElseThrow();
                assertThat(stored.getOrderStatus()).isEqualTo("register".equals(operation) ? "DELIVERED" : "RECEIVED");
                assertThat(deliveries.findAll()).filteredOn(delivery -> delivery.getOrder().getId().equals(seed.orderId()))
                        .hasSize(1);
            });
        } finally {
            removeSeed(seed);
        }
    }

    @Test
    void failedConfirmationRollsBackBothOrderAndReceipt() {
        Seed seed = createSeed(true);
        try {
            doThrow(new IllegalStateException("simulated storage error")).when(orders).flush();
            assertThatThrownBy(() -> service.confirmReceipt(seed.buyerId(), seed.orderId()))
                    .isInstanceOf(IllegalStateException.class);
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                assertThat(orders.findById(seed.orderId()).orElseThrow().getOrderStatus()).isEqualTo("DELIVERED");
                var stored = deliveries.findFirstByOrderIdOrderByIdDesc(seed.orderId()).orElseThrow();
                assertThat(stored.getReceiptConfirmedAt()).isNull();
                assertThat(stored.getAutoConfirmed()).isFalse();
            });
        } finally {
            reset(orders);
            removeSeed(seed);
        }
    }

    private String perform(String operation, Seed seed, boolean automatic) {
        try {
            if (automatic) {
                return service.autoConfirmReceipt(seed.orderId()) ? "SUCCESS" : "SKIPPED";
            }
            if ("register".equals(operation)) {
                service.registerDelivery(seed.supplierId(), seed.orderId());
            } else {
                service.confirmReceipt(seed.buyerId(), seed.orderId());
            }
            return "SUCCESS";
        } catch (GeneralException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    private List<String> runTogether(Callable<String> first, Callable<String> second) throws Exception {
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var firstResult = executor.submit(() -> startRequest(ready, start, first));
            var secondResult = executor.submit(() -> startRequest(ready, start, second));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            return List.of(firstResult.get(10, TimeUnit.SECONDS), secondResult.get(10, TimeUnit.SECONDS));
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
        }
    }

    private String startRequest(CountDownLatch ready, CountDownLatch start, Callable<String> action) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent test did not start");
        }
        return action.call();
    }

    private Seed createSeed(boolean delivered) {
        return new TransactionTemplate(transactionManager).execute(status -> {
            String prefix = "delivery-" + UUID.randomUUID();
            Company buyer = companies.save(company(prefix + "-buyer"));
            Company supplier = companies.save(company(prefix + "-supplier"));
            Order order = orders.saveAndFlush(Order.builder().buyer(buyer).supplier(supplier).orderNumber(prefix)
                    .itemName("납품 동시성 테스트").orderAmount(BigDecimal.TEN)
                    .orderStatus(delivered ? "DELIVERED" : "ACCEPTED").build());
            if (delivered) {
                deliveries.saveAndFlush(Delivery.builder().order(order).autoConfirmed(false)
                        .registeredAt(LocalDateTime.now(clock).minusDays(10)).build());
            }
            return new Seed(buyer.getId(), supplier.getId(), order.getId());
        });
    }

    private void removeSeed(Seed seed) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
            deliveries.findFirstByOrderIdOrderByIdDesc(seed.orderId()).ifPresent(deliveries::delete);
            deliveries.flush();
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
