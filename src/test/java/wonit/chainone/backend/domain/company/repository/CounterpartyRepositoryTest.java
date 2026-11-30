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
import wonit.chainone.backend.BackendApplication;

@DataJpaTest
@ContextConfiguration(classes = BackendApplication.class)
@AutoConfigureTestDatabase(replace = NONE)
class CounterpartyRepositoryTest {
    @Autowired CompanyRepository companies;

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
        var peer = save("에이스정밀", CompanyStatus.APPROVED, "자동차 가공", "124-81-20011");
        var pending = save("정밀-pending", CompanyStatus.PENDING);
        var rejected = save("정밀-rejected", CompanyStatus.REJECTED);
        for (String query : java.util.List.of("", "정밀", "차 가", "81-200", "81200")) {
            assertThat(companies.searchCompanies(self.getId(), CompanyStatus.APPROVED, query))
                    .extracting(PublicCompanyResponse::companyId).contains(peer.getId())
                    .doesNotContain(self.getId(), pending.getId(), rejected.getId());
        }
        for (String query : java.util.List.of("없는기업", "%", "_")) {
            assertThat(companies.searchCompanies(self.getId(), CompanyStatus.APPROVED, query))
                    .extracting(PublicCompanyResponse::companyId).doesNotContain(peer.getId());
        }
    }

    private Company save(String name, CompanyStatus status, String industry, String businessNumber) {
        return companies.save(Company.builder().companyName(name).loginId("test-counterparty-" + name)
                .industry(industry).businessNumber(businessNumber).password("unused").status(status).build());
    }
}
