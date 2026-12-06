package wonit.chainone.backend.domain.order.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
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
import wonit.chainone.backend.domain.order.service.OrderAcceptanceService;
import wonit.chainone.backend.domain.order.service.OrderDecisionService;
import wonit.chainone.backend.global.exception.GeneralException;

@DataJpaTest
@ContextConfiguration(classes = BackendApplication.class)
@AutoConfigureTestDatabase(replace = NONE)
@Import({OrderDecisionService.class, OrderAcceptanceService.class,
        wonit.chainone.backend.TestTradeTransactionConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderDecisionConcurrencyTest {
    @MockitoSpyBean OrderRepository orders;
    @Autowired CompanyRepository companies;
    @Autowired OrderDecisionService decisions;
    @Autowired OrderAcceptanceService acceptance;
    @Autowired PlatformTransactionManager transactionManager;

    @ParameterizedTest
    @CsvSource({"cancel,reject", "accept,cancel", "accept,reject", "cancel,cancel", "reject,reject"})
    void competingDecisionsCommitExactlyOneTerminalChoice(String firstAction, String secondAction) throws Exception {
        Seed seed = createSeed();
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        try {
            var first = executor.submit(() -> afterStart(firstAction, seed, ready, start));
            var second = executor.submit(() -> afterStart(secondAction, seed, ready, start));
            assertThat(ready.await(10, TimeUnit.SECONDS)).isTrue();
            start.countDown();
            var results = List.of(first.get(10, TimeUnit.SECONDS), second.get(10, TimeUnit.SECONDS));
            assertThat(results).contains("ORDER_STATUS_CONFLICT");
            var successful = results.stream().filter(result -> !"ORDER_STATUS_CONFLICT".equals(result)).toList();
            assertThat(successful).hasSize(1);
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                Order stored = orders.findById(seed.orderId()).orElseThrow();
                assertThat(stored.getOrderStatus()).isEqualTo(successful.getFirst());
                if ("ACCEPTED".equals(stored.getOrderStatus())) {
                    assertThat(stored.getAcceptedAt()).isNotNull();
                } else {
                    assertThat(stored.getAcceptedAt()).isNull();
                }
            });
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
            removeSeed(seed);
        }
    }

    @ParameterizedTest
    @ValueSource(strings = {"cancel", "reject"})
    void storageFailureLeavesOrderPending(String action) {
        Seed seed = createSeed();
        try {
            doThrow(new IllegalStateException("simulated storage failure")).when(orders).flush();
            assertThatThrownBy(() -> apply(action, seed)).isInstanceOf(IllegalStateException.class);
            new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
                Order stored = orders.findById(seed.orderId()).orElseThrow();
                assertThat(stored.getOrderStatus()).isEqualTo("PENDING");
                assertThat(stored.getAcceptedAt()).isNull();
            });
        } finally {
            reset(orders);
            removeSeed(seed);
        }
    }

    private String afterStart(String action, Seed seed, CountDownLatch ready, CountDownLatch start) throws Exception {
        ready.countDown();
        if (!start.await(10, TimeUnit.SECONDS)) {
            throw new IllegalStateException("Concurrent test did not start");
        }
        try {
            return apply(action, seed);
        } catch (GeneralException exception) {
            return exception.getErrorCode().getCode();
        }
    }

    private String apply(String action, Seed seed) {
        return switch (action) {
            case "cancel" -> decisions.cancel(seed.buyerId(), seed.orderId()).orderStatus();
            case "reject" -> decisions.reject(seed.supplierId(), seed.orderId()).orderStatus();
            case "accept" -> acceptance.accept(seed.supplierId(), seed.orderId()).orderStatus();
            default -> throw new IllegalArgumentException("Unknown test action");
        };
    }

    private Seed createSeed() {
        return new TransactionTemplate(transactionManager).execute(status -> {
            String prefix = "decision-" + UUID.randomUUID();
            var buyer = companies.save(company(prefix + "-buyer"));
            var supplier = companies.save(company(prefix + "-supplier"));
            var order = orders.saveAndFlush(Order.builder().orderNumber(prefix).buyer(buyer).supplier(supplier)
                    .itemName("취소 반려 테스트").orderAmount(BigDecimal.TEN).orderStatus("PENDING").build());
            return new Seed(buyer.getId(), supplier.getId(), order.getId());
        });
    }

    private void removeSeed(Seed seed) {
        new TransactionTemplate(transactionManager).executeWithoutResult(status -> {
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
