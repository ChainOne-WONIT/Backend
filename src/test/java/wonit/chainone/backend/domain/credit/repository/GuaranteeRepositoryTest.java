package wonit.chainone.backend.domain.credit.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.test.context.TestPropertySource;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;

@DataJpaTest
@TestPropertySource(properties = {
        "DB_URL=jdbc:h2:mem:guarantee;MODE=MySQL",
        "DB_USERNAME=sa",
        "DB_PASSWORD=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class GuaranteeRepositoryTest {
    @Autowired LimitApplicationRepository applications;
    @Autowired CreditLimitRepository limits;
    @Autowired EntityManager entityManager;

    @Test
    void findForGuaranteeFetchesSupplierAndApprovalCreatesActiveLimit() {
        Company supplier = company("1000000000", "청운테크(주)");
        Company buyer = company("2000000000", "대한오토(주)");
        Account account = Account.builder().company(supplier).bankCode("001").accountCode("123").build();
        CreditInfo creditInfo = CreditInfo.builder().company(supplier).build();
        entityManager.persist(account);
        entityManager.persist(creditInfo);
        LimitApplication application = LimitApplication.builder().supplierCompany(supplier).buyerCompany(buyer)
                .account(account).creditInfo(creditInfo).status(LimitApplicationStatus.PENDING_GUARANTEE).build();
        entityManager.persist(application);
        entityManager.flush();
        entityManager.clear();

        LimitApplication found = applications.findForGuarantee(application.getId()).orElseThrow();
        assertEquals("청운테크(주)", found.getSupplierCompany().getCompanyName());
        assertTrue(applications.findForGuarantee(999L).isEmpty());

        found.applyGuaranteeResult(true);
        limits.save(CreditLimit.builder().limitApplication(found).approvedAmount(new BigDecimal("500000000"))
                .usedAmount(BigDecimal.ZERO).startDate(LocalDate.now()).endDate(LocalDate.now().plusYears(1)).build());
        entityManager.flush();
        entityManager.clear();

        assertEquals(LimitApplicationStatus.APPROVED,
                applications.findById(application.getId()).orElseThrow().getStatus());
        assertEquals(0, new BigDecimal("500000000").compareTo(limits.sumActiveApprovedAmount(LocalDate.now())));
    }

    private Company company(String businessNumber, String name) {
        Company company = Company.builder().businessNumber(businessNumber).loginId("login" + businessNumber)
                .password("hash").companyName(name).status(CompanyStatus.APPROVED).build();
        entityManager.persist(company);
        return company;
    }
}
