package wonit.chainone.backend.domain.loan.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;

public interface LoanRepository extends JpaRepository<Loan, Long> {
    boolean existsByOrderIdAndStatusNot(Long orderId, LoanStatus status);

    long countByReviewStatus(LoanReviewStatus reviewStatus);

    long countByStatus(LoanStatus status);

    // 아직 갚는 중인 대출(실행·연체)의 대출금 합계
    @Query("""
            select coalesce(sum(l.loanAmount), 0) from Loan l
            where l.status in (wonit.chainone.backend.domain.loan.enums.LoanStatus.EXECUTED,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.OVERDUE)
            """)
    BigDecimal sumOutstandingLoanAmount();

    @Query("""
            select coalesce(sum(l.loanAmount), 0) from Loan l
            where l.status in (wonit.chainone.backend.domain.loan.enums.LoanStatus.EXECUTED,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.OVERDUE,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.REPAID)
            """)
    BigDecimal sumExecutedPrincipal();

    // 거절할 대출을 잠그고 대출 받은 기업까지 읽는다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select l from Loan l join fetch l.order o join fetch o.supplier
            where l.id = :loanId
            """)
    Optional<Loan> findForReview(@Param("loanId") Long loanId);

    // 승인할 대출과 그 한도 행을 함께 잠근다 (동시 승인·한도 초과 방지)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select l from Loan l
            join fetch l.order o join fetch o.supplier
            join fetch l.creditLimit
            where l.id = :loanId
            """)
    Optional<Loan> findForApproval(@Param("loanId") Long loanId);
}
