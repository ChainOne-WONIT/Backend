package wonit.chainone.backend.domain.loan.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;

/**
 * 알림·발주 체인에서 쓰는 대출 조회.
 */
public interface LoanQueryRepository extends Repository<Loan, Long> {
    @Query("""
            select l from Loan l join fetch l.order o join fetch o.supplier
            where l.reviewStatus = wonit.chainone.backend.domain.loan.enums.LoanReviewStatus.PENDING
            order by l.createdAt desc, l.id desc
            """)
    List<Loan> findPendingApproval(Pageable pageable);

    @Query("""
            select l from Loan l join fetch l.order o join fetch o.supplier
            where l.status = :status
            order by l.createdAt desc, l.id desc
            """)
    List<Loan> findByStatus(@Param("status") LoanStatus status, Pageable pageable);

    @Query("""
            select count(l) > 0 from Loan l
            where l.id = :id and l.status = :status
            """)
    boolean existsByIdAndStatus(@Param("id") Long id, @Param("status") LoanStatus status);

    @Query("select l from Loan l where l.order.id in :orderIds")
    List<Loan> findByOrderIds(@Param("orderIds") Collection<Long> orderIds);

    @Query("""
            select r.loan.id, coalesce(sum(r.principalAmount), 0) from LoanRepayment r
            where r.loan.id in :loanIds
            group by r.loan.id
            """)
    List<Object[]> sumRepaidPrincipalByLoanIds(@Param("loanIds") Collection<Long> loanIds);
}
