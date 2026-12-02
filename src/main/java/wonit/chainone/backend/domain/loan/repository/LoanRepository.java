package wonit.chainone.backend.domain.loan.repository;

import java.math.BigDecimal;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;

public interface LoanRepository extends JpaRepository<Loan, Long> {
    long countByReviewStatus(LoanReviewStatus reviewStatus);

    @Query("""
            select coalesce(sum(l.loanAmount), 0) from Loan l
            where l.status in (wonit.chainone.backend.domain.loan.enums.LoanStatus.EXECUTED,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.OVERDUE,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.REPAID)
            """)
    BigDecimal sumExecutedPrincipal();

    // 반려되지 않은 대출이 이미 있는 발주인지
    @Query("""
            select count(l) > 0 from Loan l
            where l.order.id = :orderId
              and l.reviewStatus <> wonit.chainone.backend.domain.loan.enums.LoanReviewStatus.REJECTED
            """)
    boolean existsActiveByOrderId(@Param("orderId") Long orderId);

    // 한도에서 아직 빠지지 않은 승인 대기·보류 대출 금액
    @Query("""
            select coalesce(sum(l.loanAmount), 0) from Loan l
            where l.creditLimit.id = :creditLimitId
              and l.status in (wonit.chainone.backend.domain.loan.enums.LoanStatus.REQUESTED,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.HOLD)
              and l.reviewStatus = wonit.chainone.backend.domain.loan.enums.LoanReviewStatus.PENDING
            """)
    BigDecimal sumPendingAmountByCreditLimit(@Param("creditLimitId") Long creditLimitId);

    @Query("""
            select l from Loan l join fetch l.order o
            where o.supplier.id = :companyId
            order by l.createdAt desc, l.id desc
            """)
    List<Loan> findCompanyLoans(@Param("companyId") Long companyId);
}
