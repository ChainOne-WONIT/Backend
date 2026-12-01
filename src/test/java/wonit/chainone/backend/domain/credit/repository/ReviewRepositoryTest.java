package wonit.chainone.backend.domain.credit.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.loan.repository.LoanRepaymentRepository;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.log.repository.LogRepository;

@DataJpaTest
@TestPropertySource(properties = {
        "DB_URL=jdbc:h2:mem:review;MODE=MySQL",
        "DB_USERNAME=sa",
        "DB_PASSWORD=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class ReviewRepositoryTest {
    @Autowired LimitApplicationRepository applications;
    @Autowired CreditLimitRepository limits;
    @Autowired GradeRepository grades;
    @Autowired AlertRepository alerts;
    @Autowired LogRepository logs;
    @Autowired LoanRepository loans;
    @Autowired LoanRepaymentRepository repayments;
    @Autowired EntityManager entityManager;

    @Test
    void dashboardAndListQueriesRunAgainstEmptyDatabase() {
        assertTrue(applications.search(null, null, null, null, PageRequest.of(0, 20)).isEmpty());
        assertTrue(applications.countByStatusForDashboard(null, null, null).isEmpty());
        assertTrue(applications.findPendingPreview(List.of(LimitApplicationStatus.SUBMITTED),
                null, null, null, PageRequest.of(0, 3)).isEmpty());
        assertTrue(grades.findRecentForCompanies(List.of(1L)).isEmpty());
        assertTrue(alerts.findActivePreview(LocalDateTime.now(), PageRequest.of(0, 3)).isEmpty());
        assertTrue(logs.findRecentByEmployee(1L, PageRequest.of(0, 5)).isEmpty());
        assertEquals(0, limits.sumActiveApprovedAmount(LocalDate.now()).intValue());
        assertEquals(0, limits.sumActiveUsedAmount(LocalDate.now()).intValue());
        assertEquals(0, loans.sumExecutedPrincipal().intValue());
        assertEquals(0, repayments.sumRepaidPrincipal().intValue());
    }

    @Test
    void searchAndDashboardCountsUseTheSameFilters() {
        Company applicant = Company.builder().businessNumber("1000000000").loginId("applicant")
                .password("hash").companyName("신청기업").status(CompanyStatus.APPROVED).build();
        Company buyer = Company.builder().businessNumber("2000000000").loginId("buyer")
                .password("hash").companyName("발주기업").status(CompanyStatus.APPROVED).build();
        entityManager.persist(applicant);
        entityManager.persist(buyer);
        Account account = Account.builder().company(applicant).bankCode("001").accountCode("123").build();
        CreditInfo creditInfo = CreditInfo.builder().company(applicant).build();
        entityManager.persist(account);
        entityManager.persist(creditInfo);
        LimitApplication application = LimitApplication.builder()
                .supplierCompany(applicant).buyerCompany(buyer).account(account).creditInfo(creditInfo)
                .status(LimitApplicationStatus.REVIEWING).build();
        entityManager.persist(application);
        String applicationNumber = application.getApplicationNumber();
        entityManager.flush();
        entityManager.clear();

        LocalDateTime from = LocalDate.now().minusDays(1).atStartOfDay();
        LocalDateTime until = LocalDate.now().plusDays(1).atStartOfDay();
        var page = applications.search(from, until, "신청", LimitApplicationStatus.REVIEWING,
                PageRequest.of(0, 20));

        assertEquals(1, page.getTotalElements());
        assertTrue(applicationNumber.startsWith("LA-"));
        assertEquals(35, applicationNumber.length());
        assertEquals(applicationNumber, page.getContent().getFirst().getApplicationNumber());
        assertEquals("발주기업", page.getContent().getFirst().getBuyerCompany().getCompanyName());
        assertEquals(1L, applications.countByStatusForDashboard(from, until, "신청").getFirst()[1]);
        assertEquals(1, applications.findPendingPreview(List.of(LimitApplicationStatus.REVIEWING),
                from, until, "신청", PageRequest.of(0, 3)).size());
        assertTrue(applications.findDetailById(application.getId()).isPresent());
    }
}
