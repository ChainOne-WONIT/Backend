package wonit.chainone.backend.domain.summary.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;

@DataJpaTest
@TestPropertySource(properties = {
        "DB_URL=jdbc:h2:mem:summary;MODE=MySQL",
        "DB_USERNAME=sa",
        "DB_PASSWORD=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class SummaryRepositoryTest {
    @Autowired LimitApplicationRepository applications;
    @Autowired AlertRepository alerts;
    @Autowired LoanRepository loans;
    @Autowired EntityManager entityManager;

    @Test
    void loanQueriesRunAgainstEmptyDatabase() {
        assertEquals(0, loans.countByStatus(LoanStatus.REQUESTED));
        assertEquals(0, loans.sumOutstandingLoanAmount().intValue());
    }

    @Test
    void countsApplicationsByStatus() {
        Company supplier = company("1000000000", "supplier", "신청기업");
        Company buyer = company("2000000000", "buyer", "발주기업");
        Account account = Account.builder().company(supplier).bankCode("001").accountCode("123").build();
        CreditInfo creditInfo = CreditInfo.builder().company(supplier).build();
        entityManager.persist(account);
        entityManager.persist(creditInfo);
        for (LimitApplicationStatus status : List.of(LimitApplicationStatus.SUBMITTED,
                LimitApplicationStatus.REVIEWING, LimitApplicationStatus.PENDING_GUARANTEE,
                LimitApplicationStatus.PENDING_GUARANTEE, LimitApplicationStatus.APPROVED)) {
            entityManager.persist(LimitApplication.builder().supplierCompany(supplier).buyerCompany(buyer)
                    .account(account).creditInfo(creditInfo).status(status).build());
        }
        entityManager.flush();

        assertEquals(2, applications.countByStatus(LimitApplicationStatus.PENDING_GUARANTEE));
        assertEquals(4, applications.countByStatusIn(List.of(LimitApplicationStatus.SUBMITTED,
                LimitApplicationStatus.REVIEWING, LimitApplicationStatus.PENDING_GUARANTEE)));
    }

    @Test
    void countsActiveAlertCompaniesAtOrAboveScore() {
        LocalDateTime now = LocalDateTime.of(2026, 12, 2, 10, 0);
        Company high = company("1000000001", "high", "고위험");
        Company exact = company("1000000002", "exact", "경계");
        Company low = company("1000000003", "low", "관심");
        Company ended = company("1000000004", "ended", "종료");
        alert(high, "72", null);
        alert(high, "65", null);
        alert(exact, "50", now.plusDays(1));
        alert(low, "45", null);
        alert(ended, "90", now.minusDays(1));
        entityManager.flush();

        assertEquals(3, alerts.countActiveCompanies(now));
        assertEquals(2, alerts.countActiveCompaniesWithScoreAtLeast(now, new BigDecimal("50")));
    }

    private Company company(String businessNumber, String loginId, String name) {
        Company company = Company.builder().businessNumber(businessNumber).loginId(loginId)
                .password("hash").companyName(name).status(CompanyStatus.APPROVED).build();
        entityManager.persist(company);
        return company;
    }

    private void alert(Company company, String score, LocalDateTime endAt) {
        entityManager.persist(Alert.builder().company(company).totalScore(new BigDecimal(score))
                .endAt(endAt).reasons("테스트").build());
    }
}
