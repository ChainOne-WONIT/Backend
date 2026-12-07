package wonit.chainone.backend.domain.company.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase.Replace.NONE;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.test.context.ContextConfiguration;
import wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse;
import wonit.chainone.backend.domain.company.dto.response.PublicCompanyResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.enums.Industry;
import wonit.chainone.backend.BackendApplication;

@DataJpaTest
@ContextConfiguration(classes = BackendApplication.class)
@AutoConfigureTestDatabase(replace = NONE)
class CounterpartyRepositoryTest {
    @Autowired CompanyRepository companies;
    @Autowired wonit.chainone.backend.domain.order.repository.OrderRepository orders;
    @Autowired jakarta.persistence.EntityManager entityManager;

    @Test
    void detailCountsOnlyOrdersBetweenViewerAndTarget() {
        var viewer = save("viewer", CompanyStatus.APPROVED);
        var peer = save("peer", CompanyStatus.APPROVED);
        var other = save("other", CompanyStatus.APPROVED);
        var initial = companies.findPublicDetail(peer.getId(), viewer.getId(), CompanyStatus.APPROVED).orElseThrow();
        assertThat(initial.myOrders().received()).isZero();
        assertThat(initial.myOrders().sent()).isZero();
        saveOrder("receive", peer, viewer);
        saveOrder("send1", viewer, peer);
        saveOrder("send2", viewer, peer);
        saveOrder("unrelated1", peer, other);
        saveOrder("unrelated2", other, viewer);
        var detail = companies.findPublicDetail(peer.getId(), viewer.getId(), CompanyStatus.APPROVED).orElseThrow();
        assertThat(detail.company().companyId()).isEqualTo(peer.getId());
        assertThat(orders.countByBuyerIdAndSupplierId(peer.getId(), viewer.getId())).isEqualTo(1);
        assertThat(orders.countByBuyerIdAndSupplierId(viewer.getId(), peer.getId())).isEqualTo(2);
    }

    @Test
    void detailHidesPendingRejectedAndMissingCompanies() {
        var viewer = save("viewer", CompanyStatus.APPROVED);
        for (long target : java.util.List.of(save("pending", CompanyStatus.PENDING).getId(),
                save("rejected", CompanyStatus.REJECTED).getId(), -1L)) {
            assertThat(companies.findPublicDetail(target, viewer.getId(), CompanyStatus.APPROVED)).isEmpty();
        }
    }

    private void saveOrder(String number, Company buyer, Company supplier) {
        entityManager.persist(wonit.chainone.backend.domain.order.entity.Order.builder().orderNumber(number)
                .buyer(buyer).supplier(supplier).itemName("item").orderAmount(java.math.BigDecimal.TEN).build());
    }

    @Test
    void includesApprovedPeersAndExcludesSelfAndUnapprovedCompanies() {
        var self = save("self", CompanyStatus.APPROVED);
        var peer = save("peer", CompanyStatus.APPROVED);
        var pending = save("pending", CompanyStatus.PENDING);
        var rejected = save("rejected", CompanyStatus.REJECTED);

        assertThat(companies.findCounterparties(self.getId(), CompanyStatus.APPROVED))
                .extracting(CounterpartyResponse::companyId)
                .contains(peer.getId()).doesNotContain(self.getId(), pending.getId(), rejected.getId());
    }

    private Company save(String name, CompanyStatus status) {
        return save(name, status, null, "test-counterparty-" + name);
    }

    @Test
    void searchesPublicFieldsAndFiltersIneligibleCompanies() {
        var self = save("정밀-self", CompanyStatus.APPROVED);
        var peer = save("에이스정밀", CompanyStatus.APPROVED, Industry.AUTO_PARTS, "124-81-20011");
        var pending = save("정밀-pending", CompanyStatus.PENDING);
        var rejected = save("정밀-rejected", CompanyStatus.REJECTED);
        for (String query : java.util.List.of("", "정밀", "차 부품", "81-200", "81200")) {
            assertThat(companies.searchCompanies(self.getId(), CompanyStatus.APPROVED, query))
                    .extracting(PublicCompanyResponse::companyId).contains(peer.getId())
                    .doesNotContain(self.getId(), pending.getId(), rejected.getId());
        }
        assertThat(companies.searchCompanies(self.getId(), CompanyStatus.APPROVED, "차 부품"))
                .extracting(PublicCompanyResponse::industry).containsExactly(Industry.AUTO_PARTS.getLabel());
        assertThat(companies.findPublicDetail(peer.getId(), self.getId(), CompanyStatus.APPROVED).orElseThrow()
                .company().industry()).isEqualTo(Industry.AUTO_PARTS.getLabel());
        for (String query : java.util.List.of("없는기업", "%", "_")) {
            assertThat(companies.searchCompanies(self.getId(), CompanyStatus.APPROVED, query))
                    .extracting(PublicCompanyResponse::companyId).doesNotContain(peer.getId());
        }
    }

    @Test
    void searchesEventTargetsByNameOrBusinessNumberAmongApprovedCompanies() {
        var target = save("이벤트정밀", CompanyStatus.APPROVED, null, "319-86-77001");
        var pending = save("이벤트정밀-pending", CompanyStatus.PENDING);
        var rejected = save("이벤트정밀-rejected", CompanyStatus.REJECTED);
        var page = org.springframework.data.domain.PageRequest.of(0, 20);
        for (String[] q : new String[][] {{"이벤트정밀", ""}, {"", "8677"}, {"", ""}}) {
            assertThat(companies.searchEventTargets(CompanyStatus.APPROVED, q[0], q[1], page))
                    .extracting(CounterpartyResponse::companyId).contains(target.getId())
                    .doesNotContain(pending.getId(), rejected.getId());
        }
        assertThat(companies.searchEventTargets(CompanyStatus.APPROVED, "이벤트정밀", "", page))
                .extracting(CounterpartyResponse::businessNo).contains("319-86-77001");
        for (String q : java.util.List.of("없는기업", "%", "_")) {
            assertThat(companies.searchEventTargets(CompanyStatus.APPROVED, q, "", page))
                    .extracting(CounterpartyResponse::companyId).doesNotContain(target.getId());
        }
        assertThat(companies.searchEventTargets(CompanyStatus.APPROVED, "", "",
                org.springframework.data.domain.PageRequest.of(0, 1))).hasSize(1);
    }

    private Company save(String name, CompanyStatus status, Industry industry, String businessNumber) {
        return companies.save(Company.builder().companyName(name).loginId("test-counterparty-" + name)
                .industry(industry).businessNumber(businessNumber).password("unused").status(status).build());
    }
}
