package wonit.chainone.backend.domain.credit.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.math.BigDecimal;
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
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.enums.ReviewStatusGroup;
import wonit.chainone.backend.domain.loan.repository.LoanRepaymentRepository;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.order.entity.Order;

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
    void latestApplicationGradeIgnoresNewerMonthlyGrade() {
        Company supplier = Company.builder().businessNumber("5000000000").loginId("gradeSupplier")
                .password("hash").companyName("등급기업").status(CompanyStatus.APPROVED).build();
        entityManager.persist(supplier);
        entityManager.persist(Grade.builder().company(supplier)
                .defaultProbability(new BigDecimal("0.094")).gradeStatus(GradeStatus.EXCLUDED)
                .calculatedAt(LocalDateTime.of(2026, 11, 20, 10, 0))
                .triggerType(GradeTriggerType.APPLICATION).build());
        entityManager.persist(Grade.builder().company(supplier)
                .defaultProbability(new BigDecimal("0.02")).gradeStatus(GradeStatus.STABLE)
                .calculatedAt(LocalDateTime.of(2026, 11, 21, 10, 0))
                .triggerType(GradeTriggerType.MONTHLY).build());
        entityManager.flush();

        var result = grades.findRecentForCompanies(List.of(supplier.getId()));

        assertEquals(1, result.size());
        assertEquals(new BigDecimal("0.094"), result.getFirst().getDefaultProbability());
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
        var page = applications.search(from, until, "신청", ReviewStatusGroup.PENDING.statuses(),
                PageRequest.of(0, 20));

        assertEquals(1, page.getTotalElements());
        assertEquals(0, applications.search(from, until, "신청", ReviewStatusGroup.DONE.statuses(),
                PageRequest.of(0, 20)).getTotalElements());
        assertTrue(applicationNumber.startsWith("LA-"));
        assertEquals(35, applicationNumber.length());
        assertEquals(applicationNumber, page.getContent().getFirst().getApplicationNumber());
        assertEquals("발주기업", page.getContent().getFirst().getBuyerCompany().getCompanyName());
        assertEquals(1L, applications.countByStatusForDashboard(from, until, "신청").getFirst()[1]);
        assertEquals(1, applications.findPendingPreview(List.of(LimitApplicationStatus.REVIEWING),
                from, until, "신청", PageRequest.of(0, 3)).size());
        assertTrue(applications.findDetailById(application.getId()).isPresent());
    }

    @Test
    void detailLoadsTheLinkedBasisOrder() {
        Company supplier = Company.builder().businessNumber("3000000000").loginId("supplier")
                .password("hash").companyName("협력사").status(CompanyStatus.APPROVED).build();
        Company buyer = Company.builder().businessNumber("4000000000").loginId("buyer2")
                .password("hash").companyName("발주사").status(CompanyStatus.APPROVED).build();
        entityManager.persist(supplier);
        entityManager.persist(buyer);
        Account account = Account.builder().company(supplier).bankCode("001").accountCode("456").build();
        CreditInfo creditInfo = CreditInfo.builder().company(supplier).build();
        entityManager.persist(account);
        entityManager.persist(creditInfo);
        Order order = Order.builder().orderNumber("PO-42").buyer(buyer).supplier(supplier)
                .itemName("부품").orderAmount(new BigDecimal("1000000")).build();
        entityManager.persist(order);
        LimitApplication application = LimitApplication.builder()
                .supplierCompany(supplier).buyerCompany(buyer).account(account).creditInfo(creditInfo)
                .basisOrder(order).status(LimitApplicationStatus.REVIEWING).build();
        entityManager.persist(application);
        entityManager.flush();
        entityManager.clear();

        var detail = applications.findDetailById(application.getId()).orElseThrow();
        assertEquals(order.getId(), detail.getBasisOrderId());
    }
}
