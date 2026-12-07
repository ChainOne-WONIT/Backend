package wonit.chainone.backend.domain.order.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ContextConfiguration;
import wonit.chainone.backend.BackendApplication;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.order.entity.Delivery;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.scheduler.ReceiptAutoConfirmationScheduler;
import wonit.chainone.backend.domain.order.service.OrderDeliveryService;

@DataJpaTest
@ContextConfiguration(classes = BackendApplication.class)
@AutoConfigureTestDatabase(replace = NONE)
@Import({OrderDeliveryService.class, OrderDeliveryRepositoryTest.TestClock.class,
        wonit.chainone.backend.TestTradeTransactionConfig.class})
class OrderDeliveryRepositoryTest {
    @Autowired OrderRepository orders;
    @Autowired DeliveryRepository deliveries;
    @Autowired CompanyRepository companies;
    @Autowired OrderDeliveryService service;
    @Autowired jakarta.persistence.EntityManager entityManager;
    @Autowired Clock clock;
    private Company buyer;
    private Company supplier;

    @BeforeEach
    void setUp() {
        buyer = companies.save(company("delivery-buyer"));
        supplier = companies.save(company("delivery-supplier"));
    }

    @Test
    void deliveryAndReceiptArePersistedAndVisibleInExistingDetailQueries() {
        Order order = saveOrder("ACCEPTED");
        var result = service.registerDelivery(supplier.getId(), order.getId());
        entityManager.clear();
        Delivery stored = deliveries.findById(result.deliveryId()).orElseThrow();
        assertThat(stored.getRegisteredAt()).isEqualTo(LocalDateTime.now(clock));
        assertThat(stored.getDeliveryDate()).isEqualTo(LocalDateTime.now(clock).toLocalDate());
        assertThat(stored.getPaymentDeadline()).isEqualTo(stored.getDeliveryDate().plusDays(60));
        assertThat(stored.getDelayed()).isFalse();
        assertThat(stored.getOrder().getOrderStatus()).isEqualTo("DELIVERED");
        var confirmed = service.confirmReceipt(buyer.getId(), order.getId());
        entityManager.clear();
        stored = deliveries.findById(result.deliveryId()).orElseThrow();
        assertThat(stored.getReceiptConfirmedAt()).isEqualTo(confirmed.receiptConfirmedAt());
        assertThat(stored.getAutoConfirmed()).isFalse();
        assertThat(orders.findByIdAndParticipantId(order.getId(), buyer.getId()).orElseThrow().getOrderStatus())
                .isEqualTo("RECEIVED");
    }

    @Test
    void autoConfirmationChecksTheExactTenDayBoundaryAndPreservesCompletedReceipts() {
        Order due = saveOrder("DELIVERED");
        Delivery dueDelivery = saveDelivery(due, LocalDateTime.now(clock).minusDays(10));
        Order recent = saveOrder("DELIVERED");
        saveDelivery(recent, LocalDateTime.now(clock).minusDays(10).plusSeconds(1));
        assertThat(service.autoConfirmReceipt(recent.getId())).isFalse();
        assertThat(service.autoConfirmReceipt(due.getId())).isTrue();
        assertThat(dueDelivery.getAutoConfirmed()).isTrue();
        var confirmedAt = dueDelivery.getReceiptConfirmedAt();
        assertThat(service.autoConfirmReceipt(due.getId())).isFalse();
        assertThat(dueDelivery.getReceiptConfirmedAt()).isEqualTo(confirmedAt);
        assertThat(due.getOrderStatus()).isEqualTo("RECEIVED");
    }

    @Test
    void schedulerUsesOnlyTheLatestUnconfirmedOverdueDeliveryAndPagesByOrderId() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(10);
        Order overdue = saveOrder("DELIVERED");
        saveDelivery(overdue, cutoff.minusSeconds(1));
        Order latestIsRecent = saveOrder("DELIVERED");
        saveDelivery(latestIsRecent, cutoff.minusDays(1));
        saveDelivery(latestIsRecent, cutoff.plusSeconds(1));
        Order alreadyConfirmed = saveOrder("RECEIVED");
        saveDelivery(alreadyConfirmed, cutoff.minusDays(1)).confirmReceipt(cutoff, false);
        Order noRegistrationTime = saveOrder("DELIVERED");
        saveDelivery(noRegistrationTime, null);
        Order anotherOverdue = saveOrder("DELIVERED");
        saveDelivery(anotherOverdue, cutoff);
        entityManager.flush();
        var page = PageRequest.of(0, 1);
        assertThat(deliveries.findUnconfirmedOrderIds(cutoff, 0, page)).containsExactly(overdue.getId());
        assertThat(deliveries.findUnconfirmedOrderIds(cutoff, overdue.getId(), page)).containsExactly(anotherOverdue.getId());
        new ReceiptAutoConfirmationScheduler(deliveries, service, clock).confirmOverdueReceipts();
        assertThat(deliveries.findUnconfirmedOrderIds(cutoff, 0, PageRequest.of(0, 100))).isEmpty();
        assertThat(latestIsRecent.getOrderStatus()).isEqualTo("DELIVERED");
        assertThat(noRegistrationTime.getOrderStatus()).isEqualTo("DELIVERED");
        assertThat(deliveries.findFirstByOrderIdOrderByIdDesc(overdue.getId()).orElseThrow().getAutoConfirmed()).isTrue();
    }

    private Order saveOrder(String state) {
        return orders.save(Order.builder().buyer(buyer).supplier(supplier).itemName("납품 테스트")
                .orderNumber(java.util.UUID.randomUUID().toString()).orderAmount(BigDecimal.TEN)
                .deliveryDueDate(LocalDateTime.now(clock).toLocalDate()).orderStatus(state).build());
    }

    private Delivery saveDelivery(Order order, LocalDateTime registeredAt) {
        return deliveries.saveAndFlush(Delivery.builder().order(order).registeredAt(registeredAt).autoConfirmed(false).build());
    }

    private Company company(String name) {
        return Company.builder().companyName(name).loginId(name).businessNumber(name)
                .password("unused-in-test").status(CompanyStatus.APPROVED).build();
    }

    @TestConfiguration
    public static class TestClock {
        @Bean
        @Primary
        Clock testClock() {
            return Clock.fixed(Instant.parse("2026-12-01T03:00:00Z"), ZoneId.of("Asia/Seoul"));
        }
    }
}
