package wonit.chainone.backend.domain.loan.repository;

import java.math.BigDecimal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;

public interface LoanRepository extends JpaRepository<Loan, Long> {
    boolean existsByOrderIdAndStatusNot(Long orderId, LoanStatus status);

    long countByReviewStatus(LoanReviewStatus reviewStatus);

    @Query("""
            select coalesce(sum(l.loanAmount), 0) from Loan l
            where l.status in (wonit.chainone.backend.domain.loan.enums.LoanStatus.EXECUTED,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.OVERDUE,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.REPAID)
            """)
    BigDecimal sumExecutedPrincipal();
}
