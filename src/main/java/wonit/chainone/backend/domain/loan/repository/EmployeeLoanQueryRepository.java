package wonit.chainone.backend.domain.loan.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.loan.entity.Loan;

/**
 * 리스크 경보의 전이 계산에서 쓰는 대출 잔액 조회.
 */
public interface EmployeeLoanQueryRepository extends Repository<Loan, Long> {
    // 기업들이 받은 실행 중(실행·연체) 대출 잔액 합계. [기업 ID, 금액]
    @Query("""
            select l.creditLimit.limitApplication.supplierCompany.id, coalesce(sum(l.loanAmount), 0) from Loan l
            where l.creditLimit.limitApplication.supplierCompany.id in :companyIds
              and l.status in (wonit.chainone.backend.domain.loan.enums.LoanStatus.EXECUTED,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.OVERDUE)
            group by l.creditLimit.limitApplication.supplierCompany.id
            """)
    List<Object[]> sumOutstandingByCompanies(@Param("companyIds") Collection<Long> companyIds);
}
