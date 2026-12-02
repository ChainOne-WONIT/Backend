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

public interface LoanRepository extends JpaRepository<Loan, Long> {
    long countByReviewStatus(LoanReviewStatus reviewStatus);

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
}
