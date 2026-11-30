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
@AutoConfigureTestDatabase(replace = NONE)
class OrderRepositoryTest {
    @Autowired
    private CompanyRepository companyRepository;

    @Autowired
    private OrderRepository orderRepository;

    private Company myCompany;
    private Company counterparty;
    private Company unrelatedCompany;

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
