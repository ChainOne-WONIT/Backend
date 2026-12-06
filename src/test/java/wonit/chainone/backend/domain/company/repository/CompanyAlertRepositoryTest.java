package wonit.chainone.backend.domain.company.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderCounterpartyRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;
import wonit.chainone.backend.domain.term.repository.CompanyTermRepository;

@DataJpaTest
@TestPropertySource(properties = {
        "DB_URL=jdbc:h2:mem:company-alert;MODE=MySQL",
        "DB_USERNAME=sa",
        "DB_PASSWORD=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class CompanyAlertRepositoryTest {
    static final LocalDateTime NOW = LocalDateTime.of(2026, 12, 3, 10, 0);
    static final List<String> EXCLUDED = List.of("CANCELED", "REJECTED");
    static final List<String> IN_PROGRESS = List.of("ACCEPTED", "DELIVERED", "RECEIVED", "PAID");

    @Autowired OrderCounterpartyRepository orders;
    @Autowired AlertRepository alerts;
    @Autowired CompanyTermRepository companyTerms;
    @Autowired EntityManager entityManager;

    @Test
    void findsCounterpartiesInBothDirectionsExceptCanceledOrRejected() {
        Company me = company("100");
        Company buyer = company("200");
        Company supplier = company("300");
        Company canceled = company("400");
        Company stranger = company("500");
        order(buyer, me, "ACCEPTED");
        order(buyer, me, "COMPLETED");
        order(me, supplier, "PENDING");
        order(me, canceled, "CANCELED");
        order(stranger, buyer, "ACCEPTED");
        entityManager.flush();

        List<Long> ids = orders.findCounterpartyIds(me.getId(), EXCLUDED);

        assertEquals(List.of(buyer.getId(), supplier.getId()), ids.stream().sorted().toList());

        List<Order> inProgress = orders.findWithCounterparties(me.getId(), ids, IN_PROGRESS);
        assertEquals(1, inProgress.size());
        assertEquals(buyer.getId(), inProgress.get(0).getBuyer().getId());
    }

    @Test
    void splitsCurrentAndRecentlyResolvedAlerts() {
        Company target = company("600");
        Company other = company("700");
        Alert open = alert(target, "55", null);
        Alert endsLater = alert(target, "70", NOW.plusDays(1));
        Alert recentlyResolved = alert(target, "45", NOW.minusDays(3));
        alert(target, "45", NOW.minusDays(31));
        alert(other, "80", null);
        entityManager.flush();
        entityManager.clear();

        List<Alert> current = alerts.findCurrentByCompanies(List.of(target.getId()), NOW);
        List<Alert> resolved = alerts.findResolvedByCompanies(List.of(target.getId()), NOW.minusDays(30), NOW);

        assertEquals(List.of(endsLater.getId(), open.getId()), current.stream().map(Alert::getId).toList());
        assertEquals(List.of(recentlyResolved.getId()), resolved.stream().map(Alert::getId).toList());
    }

    @Test
    void findsOnlyAgreedConsents() {
        Company target = company("800");
        Term financial = term("FINANCIAL_INFO");
        Term credit = term("CREDIT_INFO");
        entityManager.persist(CompanyTerm.builder().company(target).term(financial).agreed(true).build());
        entityManager.persist(CompanyTerm.builder().company(target).term(credit).agreed(false).build());
        entityManager.flush();
        entityManager.clear();

        List<CompanyTerm> agreed = companyTerms.findAgreedByCompanies(List.of(target.getId()));

        assertEquals(1, agreed.size());
        assertEquals("FINANCIAL_INFO", agreed.get(0).getTerm().getTermType());
    }

    private Company company(String number) {
        Company company = Company.builder().businessNumber(number).loginId("login" + number)
                .password("pw").companyName("기업" + number).status(CompanyStatus.APPROVED).build();
        entityManager.persist(company);
        return company;
    }

    private void order(Company buyer, Company supplier, String status) {
        entityManager.persist(Order.builder().orderNumber("PO-" + System.nanoTime()).buyer(buyer)
                .supplier(supplier).itemName("부품").orderAmount(new BigDecimal("1000000"))
                .orderStatus(status).build());
    }

    private Alert alert(Company company, String score, LocalDateTime endAt) {
        Alert alert = Alert.builder().company(company).totalScore(new BigDecimal(score)).endAt(endAt).build();
        entityManager.persist(alert);
        return alert;
    }

    private Term term(String type) {
        Term term = Term.builder().termType(type).version("1").termTitle(type).active(true).required(false).build();
        entityManager.persist(term);
        return term;
    }
}
