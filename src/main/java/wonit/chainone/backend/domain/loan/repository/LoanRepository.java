package wonit.chainone.backend.domain.loan.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;

public interface LoanRepository extends JpaRepository<Loan, Long> {
    boolean existsByOrderIdAndStatusNot(Long orderId, LoanStatus status);
}
