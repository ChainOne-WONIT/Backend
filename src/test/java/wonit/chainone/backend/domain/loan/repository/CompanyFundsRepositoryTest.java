package wonit.chainone.backend.domain.loan.repository;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.TestPropertySource;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CreditInfoRepository;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.GradeTriggerType;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderFundRepository;

@DataJpaTest
@TestPropertySource(properties = {
        "DB_URL=jdbc:h2:mem:funds;MODE=MySQL",
        "DB_USERNAME=sa",
        "DB_PASSWORD=",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.jpa.hibernate.ddl-auto=create-drop"
})
class CompanyFundsRepositoryTest {
    @Autowired LoanRepository loans;
    @Autowired LoanRepaymentRepository repayments;
    @Autowired CreditLimitRepository limits;
    @Autowired LimitApplicationRepository applications;
    @Autowired OrderFundRepository orders;
    @Autowired GradeRepository grades;
    @Autowired CreditInfoRepository creditInfos;
    @Autowired EntityManager entityManager;

    @Test
    void fundQueriesFollowSupplierBuyerAndLoanState() {
        Company me = company("1000000000", "me", "동진산업(주)");
        Company daehan = company("2000000000", "daehan", "대한오토(주)");
        Company sewon = company("3000000000", "sewon", "세원기공(주)");
        Account account = persist(Account.builder().company(me).bankCode("001").accountCode("123").build());
        CreditInfo oldInfo = persist(CreditInfo.builder().company(me).build());
        CreditInfo newInfo = persist(CreditInfo.builder().company(me).build());
        LimitApplication approved = persist(LimitApplication.builder().supplierCompany(me).buyerCompany(daehan)
                .account(account).creditInfo(newInfo).status(LimitApplicationStatus.APPROVED).build());
        CreditLimit limit = persist(CreditLimit.builder().limitApplication(approved)
                .approvedAmount(new BigDecimal("2200000000")).usedAmount(new BigDecimal("1360000000"))
                .startDate(LocalDate.now().minusMonths(1)).endDate(LocalDate.now().plusMonths(11)).build());
        Order accepted = persist(order(daehan, me, "PO-1", LocalDateTime.now().minusDays(3)));
        Order acceptedOther = persist(order(daehan, me, "PO-2", LocalDateTime.now().minusDays(2)));
        persist(order(sewon, me, "PO-3", LocalDateTime.now().minusDays(1)));
        persist(order(daehan, sewon, "PO-4", null));
        persist(Loan.builder().loanAmount(new BigDecimal("300000000")).order(accepted).creditLimit(limit)
                .status(LoanStatus.REQUESTED).reviewStatus(LoanReviewStatus.PENDING).build());
        persist(Loan.builder().loanAmount(new BigDecimal("100000000")).order(acceptedOther).creditLimit(limit)
                .status(LoanStatus.REQUESTED).reviewStatus(LoanReviewStatus.REJECTED).build());
        persist(Grade.builder().company(me).gradeStatus(GradeStatus.WATCH).triggerType(GradeTriggerType.MONTHLY)
                .calculatedAt(LocalDateTime.of(2026, 10, 1, 0, 0)).build());
        Grade latest = persist(Grade.builder().company(me).gradeStatus(GradeStatus.STABLE)
                .triggerType(GradeTriggerType.MONTHLY).calculatedAt(LocalDateTime.of(2026, 11, 1, 0, 0)).build());
        entityManager.flush();
        entityManager.clear();

        assertEquals(List.of(limit.getId()), limits.findLatestForUpdate(me.getId(), daehan.getId(),
                PageRequest.of(0, 1)).stream().map(CreditLimit::getId).toList());
        assertTrue(limits.findLatestForUpdate(me.getId(), sewon.getId(), PageRequest.of(0, 1)).isEmpty());
        assertTrue(loans.existsActiveByOrderId(accepted.getId()));
        assertFalse(loans.existsActiveByOrderId(acceptedOther.getId()));
        assertEquals(0, new BigDecimal("300000000").compareTo(loans.sumPendingAmountByCreditLimit(limit.getId())));
        assertEquals(2, loans.findCompanyLoans(me.getId()).size());
        assertTrue(loans.findCompanyLoans(daehan.getId()).isEmpty());
        assertTrue(repayments.findLastRepaidAt(List.of(accepted.getId())).isEmpty());

        assertEquals(List.of("대한오토(주)", "세원기공(주)"), orders.findAcceptedBuyers(me.getId()).stream()
                .map(Company::getCompanyName).sorted().toList());
        assertTrue(orders.existsAccepted(me.getId(), sewon.getId()));
        assertFalse(orders.existsAccepted(sewon.getId(), daehan.getId()));
        assertEquals("대한오토(주)", orders.findWithPartiesById(accepted.getId()).orElseThrow()
                .getBuyer().getCompanyName());

        assertEquals(1, applications.findAllBySupplier(me.getId()).size());
        assertEquals(1, applications.findBySupplierAndBuyer(me.getId(), daehan.getId()).size());
        assertEquals(1, limits.findByApplicationIds(List.of(approved.getId())).size());
        assertEquals(latest.getId(), grades.findFirstByCompanyIdOrderByCalculatedAtDescIdDesc(me.getId())
                .orElseThrow().getId());
        assertEquals(newInfo.getId(), creditInfos.findFirstByCompanyIdOrderByIdDesc(me.getId())
                .orElseThrow().getId());
        assertTrue(oldInfo.getId() < newInfo.getId());
    }

    private Company company(String businessNumber, String loginId, String name) {
        return persist(Company.builder().businessNumber(businessNumber).loginId(loginId).password("hash")
                .companyName(name).status(CompanyStatus.APPROVED).build());
    }

    private Order order(Company buyer, Company supplier, String number, LocalDateTime acceptedAt) {
        return Order.builder().orderNumber(number).buyer(buyer).supplier(supplier).itemName("도어 트림 패널")
                .orderAmount(new BigDecimal("680000000")).acceptedAt(acceptedAt)
                .orderStatus(acceptedAt == null ? "PENDING" : "ACCEPTED").build();
    }

    private <T> T persist(T entity) {
        entityManager.persist(entity);
        return entity;
    }
}
