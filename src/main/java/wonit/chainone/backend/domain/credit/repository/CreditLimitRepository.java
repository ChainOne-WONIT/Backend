package wonit.chainone.backend.domain.credit.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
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

    // 공급 기업 → 발주처 승인 한도 중 보증 만료가 가장 늦은 것. 대출 신청이 한도 잔액을 같이 보도록 잠근다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select c from CreditLimit c join fetch c.limitApplication a
            where a.supplierCompany.id = :supplierId and a.buyerCompany.id = :buyerId
              and a.status = wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus.APPROVED
            order by c.endDate desc, c.id desc
            """)
    List<CreditLimit> findLatestForUpdate(@Param("supplierId") Long supplierId,
                                          @Param("buyerId") Long buyerId,
                                          Pageable pageable);

    @Query("select c from CreditLimit c where c.limitApplication.id in :applicationIds")
    List<CreditLimit> findByApplicationIds(@Param("applicationIds") Collection<Long> applicationIds);
}
