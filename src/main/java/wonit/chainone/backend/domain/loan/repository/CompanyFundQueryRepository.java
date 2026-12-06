package wonit.chainone.backend.domain.loan.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.account.entity.Account;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;
import wonit.chainone.backend.domain.term.entity.Term;

/**
 * 기업 화면의 생산자금(한도 신청·대출)과 내 정보에서 쓰는 조회.
 */
public interface CompanyFundQueryRepository extends Repository<LimitApplication, Long> {
    @Query("""
            select la from LimitApplication la join fetch la.buyerCompany
            where la.supplierCompany.id = :companyId
            order by la.createdAt desc, la.id desc
            """)
    List<LimitApplication> findApplications(@Param("companyId") Long companyId);

    @Query("""
            select l from Loan l
            join fetch l.order o join fetch o.buyer join fetch o.supplier
            join fetch l.creditLimit cl join fetch cl.limitApplication
            where o.supplier.id = :companyId
              and l.reviewStatus <> wonit.chainone.backend.domain.loan.enums.LoanReviewStatus.REJECTED
            order by l.createdAt desc, l.id desc
            """)
    List<Loan> findLoans(@Param("companyId") Long companyId);

    @Query("select a from Account a where a.company.id = :companyId order by a.id desc")
    List<Account> findAccounts(@Param("companyId") Long companyId);

    @Query("select ct from CompanyTerm ct join fetch ct.term where ct.company.id = :companyId order by ct.term.id")
    List<CompanyTerm> findConsents(@Param("companyId") Long companyId);

    @Query("select t from Term t where t.active = true order by t.id")
    List<Term> findActiveTerms();

    // [대출 ID, 마지막 상환일시]
    @Query("""
            select r.loan.id, max(r.repaidAt) from LoanRepayment r
            where r.loan.id in :loanIds
            group by r.loan.id
            """)
    List<Object[]> findLastRepaidAt(@Param("loanIds") Collection<Long> loanIds);
}
