package wonit.chainone.backend.domain.loan.repository;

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
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.order.entity.Order;

@DataJpaTest
@TestPropertySource(properties = {
        "DB_URL=jdbc:h2:mem:loanapproval;MODE=MySQL",
        "DB_USERNAME=sa",
        "DB_PASSWORD=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class LoanApprovalRepositoryTest {
    @Autowired LoanRepository loans;
    @Autowired EntityManager entityManager;

    @Test
    void findForApprovalLoadsOrderSupplierAndLimitAndApprovalIsPersisted() {
        Company supplier = persist(Company.builder().businessNumber("1000000000").loginId("supplier")
                .password("hash").companyName("청운테크(주)").status(CompanyStatus.APPROVED).build());
        Company buyer = persist(Company.builder().businessNumber("2000000000").loginId("buyer")
                .password("hash").companyName("대한오토(주)").status(CompanyStatus.APPROVED).build());
        Account account = persist(Account.builder().company(supplier).bankCode("001").accountCode("1").build());
        CreditInfo creditInfo = persist(CreditInfo.builder().company(supplier).build());
        LimitApplication application = persist(LimitApplication.builder().supplierCompany(supplier)
                .buyerCompany(buyer).account(account).creditInfo(creditInfo)
                .status(LimitApplicationStatus.APPROVED).build());
        CreditLimit limit = persist(CreditLimit.builder().limitApplication(application)
                .approvedAmount(new BigDecimal("1000000000")).usedAmount(BigDecimal.ZERO)
                .startDate(LocalDate.now().minusDays(1)).endDate(LocalDate.now().plusYears(1)).build());
        Order order = persist(Order.builder().orderNumber("PO-1").buyer(buyer).supplier(supplier)
                .itemName("도어 트림").orderAmount(new BigDecimal("500000000"))
                .deliveryDueDate(LocalDate.of(2027, 1, 5)).orderStatus("ACCEPTED").build());
        Loan loan = persist(Loan.builder().loanAmount(new BigDecimal("400000000")).order(order)
                .creditLimit(limit).status(LoanStatus.REQUESTED).reviewStatus(LoanReviewStatus.PENDING).build());
        Employee reviewer = persist(Employee.builder().employeeNumber("E1").name("이도윤")
                .role(EmployeeRole.REVIEWER).build());
        entityManager.flush();
        entityManager.clear();

        Loan found = loans.findForApproval(loan.getId()).orElseThrow();
        assertEquals("청운테크(주)", found.getOrder().getSupplier().getCompanyName());
        assertEquals(LocalDate.of(2027, 1, 5), found.getOrder().getDeliveryDueDate());
        found.getCreditLimit().reserve(found.getLoanAmount());
        found.approveAndExecute(entityManager.find(Employee.class, reviewer.getId()), LocalDate.now(),
                LocalDate.of(2027, 3, 6));
        entityManager.flush();
        entityManager.clear();

        Loan saved = loans.findById(loan.getId()).orElseThrow();
        assertEquals(LoanStatus.EXECUTED, saved.getStatus());
        assertEquals(LoanReviewStatus.APPROVED, saved.getReviewStatus());
        assertEquals(LocalDate.of(2027, 3, 6), saved.getLoanExpirationDate());
        assertEquals(reviewer.getId(), saved.getEmployee().getId());
        assertEquals(0, new BigDecimal("400000000").compareTo(
                entityManager.find(CreditLimit.class, limit.getId()).getUsedAmount()));
        assertTrue(loans.findForApproval(999L).isEmpty());
    }

    private <T> T persist(T entity) {
        entityManager.persist(entity);
        return entity;
    }
}
