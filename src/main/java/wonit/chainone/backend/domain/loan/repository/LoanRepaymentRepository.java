package wonit.chainone.backend.domain.loan.repository;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.loan.entity.LoanRepayment;

public interface LoanRepaymentRepository extends JpaRepository<LoanRepayment, Long> {
    @Query("select coalesce(sum(r.principalAmount), 0) from LoanRepayment r")
    BigDecimal sumRepaidPrincipal();

    // [대출 ID, 마지막 상환일시]
    @Query("""
            select r.loan.id, max(r.repaidAt) from LoanRepayment r
            where r.loan.id in :loanIds
            group by r.loan.id
            """)
    List<Object[]> findLastRepaidAt(@Param("loanIds") Collection<Long> loanIds);
}
