package wonit.chainone.backend.domain.company.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.entity.Alert;

public interface AlertRepository extends JpaRepository<Alert, Long> {
    @Query("""
            select a from Alert a join fetch a.company
            where a.endAt is null or a.endAt > :now
            order by a.totalScore desc, a.id desc
            """)
    List<Alert> findActivePreview(@Param("now") LocalDateTime now, Pageable pageable);

    @Query("""
            select count(distinct a.company.id) from Alert a
            where a.endAt is null or a.endAt > :now
            """)
    long countActiveCompanies(@Param("now") LocalDateTime now);

    // 기업의 진행 중인 경보 중 점수가 가장 높은 것. 이벤트 반영이 겹치지 않게 잠근다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select a from Alert a
            where a.company.id = :companyId and (a.endAt is null or a.endAt > :now)
            order by a.totalScore desc, a.id desc
            """)
    List<Alert> findActiveByCompanyForUpdate(@Param("companyId") Long companyId,
                                             @Param("now") LocalDateTime now,
                                             Pageable pageable);

    @Query("select a from Alert a join fetch a.company where a.id = :alertId")
    Optional<Alert> findWithCompanyById(@Param("alertId") Long alertId);

    @Query("""
            select a from Alert a join fetch a.company
            where a.company.id in :companyIds and (a.endAt is null or a.endAt > :now)
            order by a.totalScore desc, a.id desc
            """)
    List<Alert> findCurrentByCompanies(@Param("companyIds") Collection<Long> companyIds,
                                       @Param("now") LocalDateTime now);

    @Query("""
            select a from Alert a join fetch a.company
            where a.company.id in :companyIds and a.endAt <= :now and a.endAt >= :since
            order by a.endAt desc, a.id desc
            """)
    List<Alert> findResolvedByCompanies(@Param("companyIds") Collection<Long> companyIds,
                                        @Param("since") LocalDateTime since,
                                        @Param("now") LocalDateTime now);

    @Query("""
            select count(distinct a.company.id) from Alert a
            where (a.endAt is null or a.endAt > :now) and a.totalScore >= :minScore
            """)
    long countActiveCompaniesWithScoreAtLeast(@Param("now") LocalDateTime now,
                                              @Param("minScore") BigDecimal minScore);

    @Query("""
            select a from Alert a join fetch a.company c
            where c.id in :companyIds and (a.endAt is null or a.endAt > :now)
            """)
    List<Alert> findActiveByCompanyIds(@Param("companyIds") Collection<Long> companyIds,
                                       @Param("now") LocalDateTime now);
}
