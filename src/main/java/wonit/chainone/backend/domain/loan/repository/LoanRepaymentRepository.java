package wonit.chainone.backend.domain.loan.repository;

import java.math.BigDecimal;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import wonit.chainone.backend.domain.loan.entity.LoanRepayment;

public interface LoanRepaymentRepository extends JpaRepository<LoanRepayment, Long> {
    @Query("select coalesce(sum(r.principalAmount), 0) from LoanRepayment r")
    BigDecimal sumRepaidPrincipal();
}
