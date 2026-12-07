package wonit.chainone.backend.domain.order.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.ContextConfiguration;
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
import wonit.chainone.backend.global.exception.GeneralException;

@DataJpaTest
@ContextConfiguration(classes = BackendApplication.class)
@AutoConfigureTestDatabase(replace = NONE)
@Import({OrderAcceptanceService.class, wonit.chainone.backend.TestTradeTransactionConfig.class})
@Transactional(propagation = Propagation.NOT_SUPPORTED)
class OrderAcceptanceConcurrencyTest {
    @Autowired OrderRepository orders;
    @Autowired CompanyRepository companies;
    @Autowired OrderAcceptanceService service;
    @Autowired PlatformTransactionManager transactionManager;

    @Test
    void concurrentRequestsCommitExactlyOneAcceptance() throws Exception {
        var transaction = new TransactionTemplate(transactionManager);
        Seed seed = transaction.execute(status -> {
            String prefix = "accept-" + UUID.randomUUID();
            var buyer = companies.save(company(prefix + "-buyer"));
            var supplier = companies.save(company(prefix + "-supplier"));
            var order = orders.saveAndFlush(Order.builder().orderNumber(prefix).buyer(buyer).supplier(supplier)
                    .itemName("동시 수락 테스트").orderAmount(BigDecimal.TEN).orderStatus("PENDING").build());
            return new Seed(buyer.getId(), supplier.getId(), order.getId());
        });
        var executor = Executors.newFixedThreadPool(2);
        var ready = new CountDownLatch(2);
        var start = new CountDownLatch(1);
        java.util.concurrent.Callable<String> request = () -> {
            ready.countDown();
            if (!start.await(10, TimeUnit.SECONDS)) {
                throw new IllegalStateException("Concurrent test did not start");
            }
            try {
                return service.accept(seed.supplierId(), seed.orderId()).orderStatus();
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
                    .containsExactlyInAnyOrder("ACCEPTED", "ORDER_STATUS_CONFLICT");
            transaction.executeWithoutResult(status -> {
                Order stored = orders.findById(seed.orderId()).orElseThrow();
                assertThat(stored.getOrderStatus()).isEqualTo("ACCEPTED");
                assertThat(stored.getAcceptedAt()).isNotNull();
                assertThat(stored.getParentOrder()).isNull();
            });
        } finally {
            start.countDown();
            executor.shutdownNow();
            executor.awaitTermination(10, TimeUnit.SECONDS);
            transaction.executeWithoutResult(status -> {
                orders.deleteById(seed.orderId());
                orders.flush();
                companies.deleteAllById(List.of(seed.buyerId(), seed.supplierId()));
            });
        }
    }

    private Company company(String name) {
        return Company.builder().companyName(name).loginId(name).businessNumber(name)
                .password("unused-in-test").status(CompanyStatus.APPROVED).build();
    }

    private record Seed(Long buyerId, Long supplierId, Long orderId) {}
}
