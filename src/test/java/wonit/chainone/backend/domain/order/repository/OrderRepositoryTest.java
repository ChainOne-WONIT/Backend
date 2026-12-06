package wonit.chainone.backend.domain.order.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;

import java.math.BigDecimal;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.order.entity.Order;

@DataJpaTest
@org.springframework.test.context.ContextConfiguration(classes = wonit.chainone.backend.BackendApplication.class)
@AutoConfigureTestDatabase(replace = NONE)
@org.springframework.context.annotation.Import({
        wonit.chainone.backend.domain.order.service.OrderRegistrationService.class,
        wonit.chainone.backend.domain.order.service.OrderAcceptanceService.class,
        wonit.chainone.backend.TestTradeTransactionConfig.class})
class OrderRepositoryTest {
    @Autowired
    private wonit.chainone.backend.domain.order.service.OrderRegistrationService registrationService;
    @Autowired
    private wonit.chainone.backend.domain.order.service.OrderAcceptanceService acceptanceService;

    @Autowired
    private jakarta.persistence.EntityManager entityManager;
    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private OrderRepository orderRepository;

    private Company myCompany;
    private Company counterparty;
    private Company unrelatedCompany;

    @Test
    void parentReferenceSupportsBranchesAndSurvivesChildAcceptance() {
        Order parent = saveOrder("parent", unrelatedCompany, myCompany, "ACCEPTED");
        var firstRequest = childRequest(counterparty.getId(), parent.getId());
        var secondRequest = childRequest(unrelatedCompany.getId(), parent.getId());
        var first = registrationService.register(myCompany.getId(), firstRequest);
        var second = registrationService.register(myCompany.getId(), secondRequest);
        acceptanceService.accept(counterparty.getId(), first.orderId());
        entityManager.clear();

        Order storedFirst = orderRepository.findById(first.orderId()).orElseThrow();
        Order storedSecond = orderRepository.findById(second.orderId()).orElseThrow();
        assertThat(storedFirst.getParentOrder().getId()).isEqualTo(parent.getId());
        assertThat(storedSecond.getParentOrder().getId()).isEqualTo(parent.getId());
        assertThat(storedFirst.getOrderStatus()).isEqualTo("ACCEPTED");
        assertThat(storedSecond.getOrderStatus()).isEqualTo("PENDING");
        assertThat(orderRepository.findById(parent.getId()).orElseThrow().getOrderStatus()).isEqualTo("ACCEPTED");
    }

    private wonit.chainone.backend.domain.order.dto.request.OrderRegistrationRequest childRequest(
            Long supplierId, Long parentOrderId) {
        return new wonit.chainone.backend.domain.order.dto.request.OrderRegistrationRequest(
                supplierId, "하위 발주", BigDecimal.TEN, BigDecimal.TEN,
                java.time.LocalDate.of(2027, 1, 14), "납품 장소",
                java.time.LocalDate.of(2027, 3, 15), null, parentOrderId);
    }

    @Test
    void registeredOrderHasFinalNumberAndCanBeReadByBothParticipants() {
        var request = new wonit.chainone.backend.domain.order.dto.request.OrderRegistrationRequest(
                counterparty.getId(), "도어 힌지", BigDecimal.TEN, new BigDecimal("240000000"),
                java.time.LocalDate.of(2027, 1, 14), "화성 공장",
                java.time.LocalDate.of(2027, 3, 15), "화면 메모", null);
        var first = registrationService.register(myCompany.getId(), request);
        var second = registrationService.register(myCompany.getId(), request);
        entityManager.clear();

        assertThat(first.orderNumber()).isEqualTo("PO-" + first.orderId());
        assertThat(second.orderNumber()).isNotEqualTo(first.orderNumber());
        assertThat(first.createdAt()).isNotNull();
        Order stored = orderRepository.findByIdAndParticipantId(first.orderId(), myCompany.getId()).orElseThrow();
        assertThat(stored.getOrderNumber()).isEqualTo(first.orderNumber());
        assertThat(stored.getOrderStatus()).isEqualTo("PENDING");
        assertThat(stored.getBuyerId()).isEqualTo(myCompany.getId());
        assertThat(stored.getSupplierId()).isEqualTo(counterparty.getId());
        assertThat(stored.getOrderAmount()).isEqualByComparingTo("240000000");
        assertThat(stored.getParentOrder()).isNull();
        assertThat(orderRepository.findByIdAndParticipantId(first.orderId(), counterparty.getId())).isPresent();
        assertThat(orderRepository.findByIdAndParticipantId(first.orderId(), unrelatedCompany.getId())).isEmpty();
    }

    @BeforeEach
    void setUp() {
        myCompany = saveCompany("buyer");
        counterparty = saveCompany("supplier");
        unrelatedCompany = saveCompany("unrelated");
    }

    @Test
    void listQueriesIncludeOnlyTheRequestedCompanyAndDirection() {
        Order sent = saveOrder("sent", myCompany, counterparty);
        Order received = saveOrder("received", counterparty, myCompany);
        saveOrder("other", counterparty, unrelatedCompany);
        Long companyId = myCompany.getId();
        Sort newestFirst = Sort.by(Sort.Direction.DESC, "id");
        PageRequest firstPage = PageRequest.of(0, 10, newestFirst);

        assertThat(orderRepository.findCompanyOrders(companyId, true, true, false, firstPage))
                .extracting(Order::getId)
                .containsExactly(received.getId(), sent.getId());
        assertThat(orderRepository.findCompanyOrders(companyId, true, false, false, firstPage))
                .extracting(Order::getId)
                .containsExactly(sent.getId());
        assertThat(orderRepository.findCompanyOrders(companyId, false, true, false, firstPage))
                .extracting(Order::getId)
                .containsExactly(received.getId());
        assertThat(orderRepository.findCompanyOrders(companyId, true, true, false, PageRequest.of(1, 1, newestFirst)))
                .extracting(Order::getId)
                .containsExactly(sent.getId());

        Order toConfirm = saveOrder("delivered", myCompany, counterparty, "DELIVERED");
        saveOrder("other-delivered", unrelatedCompany, counterparty, "DELIVERED");
        assertThat(orderRepository.findCompanyOrders(companyId, true, true, true, firstPage))
                .extracting(Order::getId)
                .containsExactly(toConfirm.getId(), received.getId());
    }

    @Test
    void onlyTheBuyerOrSupplierCanFindAnOrderById() {
        Order order = saveOrder("detail", myCompany, counterparty);

        assertThat(orderRepository.findByIdAndParticipantId(order.getId(), myCompany.getId())).isPresent();
        assertThat(orderRepository.findByIdAndParticipantId(order.getId(), counterparty.getId())).isPresent();
        assertThat(orderRepository.findByIdAndParticipantId(order.getId(), unrelatedCompany.getId())).isEmpty();
    }

    private Company saveCompany(String name) {
        String testIdentifier = "order-repo-" + name;
        return companyRepository.save(Company.builder()
                .businessNumber(testIdentifier)
                .loginId(testIdentifier)
                .password("unused-in-repository-test")
                .companyName(name)
                .status(CompanyStatus.APPROVED)
                .build());
    }

    private Order saveOrder(String number, Company buyer, Company supplier) {
        return saveOrder(number, buyer, supplier, "PENDING");
    }

    private Order saveOrder(String number, Company buyer, Company supplier, String status) {
        return orderRepository.save(Order.builder()
                .orderNumber(number)
                .buyer(buyer)
                .supplier(supplier)
                .itemName("Repository test item")
                .orderAmount(BigDecimal.TEN)
                .orderStatus(status)
                .build());
    }
}
