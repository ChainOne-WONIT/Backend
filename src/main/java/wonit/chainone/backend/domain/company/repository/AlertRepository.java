package wonit.chainone.backend.domain.company.repository;

import java.math.BigDecimal;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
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
