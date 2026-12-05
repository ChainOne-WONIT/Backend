package wonit.chainone.backend.domain.credit.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;

public interface CreditLimitRepository extends JpaRepository<CreditLimit, Long> {
    List<CreditLimit> findByLimitApplicationIdIn(Collection<Long> applicationIds);

    @Query("""
            select coalesce(sum(c.approvedAmount), 0) from CreditLimit c
            where c.startDate <= :today and c.endDate >= :today
            """)
    BigDecimal sumActiveApprovedAmount(@Param("today") LocalDate today);

    @Query("""
            select coalesce(sum(c.usedAmount), 0) from CreditLimit c
            where c.startDate <= :today and c.endDate >= :today
            """)
    BigDecimal sumActiveUsedAmount(@Param("today") LocalDate today);
}
