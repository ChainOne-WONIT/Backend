package wonit.chainone.backend.domain.loan.repository;

import java.math.BigDecimal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;

public interface LoanRepository extends JpaRepository<Loan, Long> {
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
}
