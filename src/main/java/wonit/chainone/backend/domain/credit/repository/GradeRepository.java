package wonit.chainone.backend.domain.credit.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.credit.entity.Grade;

public interface GradeRepository extends JpaRepository<Grade, Long> {
    @Query("""
            select g from Grade g join fetch g.company
            where g.company.id in :companyIds
              and g.triggerType = wonit.chainone.backend.domain.credit.enums.GradeTriggerType.APPLICATION
              and g.calculatedAt = (
                  select max(recent.calculatedAt) from Grade recent
                  where recent.company.id = g.company.id
                    and recent.triggerType = wonit.chainone.backend.domain.credit.enums.GradeTriggerType.APPLICATION)
            order by g.calculatedAt desc, g.id desc
            """)
    List<Grade> findRecentForCompanies(@Param("companyIds") Collection<Long> companyIds);

    @Query("""
            select g from Grade g join fetch g.company
            where g.company.id in :companyIds
              and g.calculatedAt = (
                  select max(recent.calculatedAt) from Grade recent
                  where recent.company.id = g.company.id)
            order by g.calculatedAt desc, g.id desc
            """)
    List<Grade> findRecentAnyForCompanies(@Param("companyIds") Collection<Long> companyIds);

    Optional<Grade> findFirstByCompanyIdOrderByCalculatedAtDescIdDesc(Long companyId);
}
