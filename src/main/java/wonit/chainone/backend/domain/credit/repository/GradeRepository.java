package wonit.chainone.backend.domain.credit.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.credit.entity.Grade;

public interface GradeRepository extends JpaRepository<Grade, Long> {

    /** 기업마다 최신 등급 한 줄만 조회합니다. 산출일시가 가장 늦은 등급이고, 같으면 id가 큰 등급입니다. */
    @Query("""
            SELECT grade FROM Grade grade
            WHERE grade.company.id IN :companyIds
            AND NOT EXISTS (
                SELECT 1 FROM Grade latest
                WHERE latest.company = grade.company
                AND (
                    latest.calculatedAt > grade.calculatedAt
                    OR (latest.calculatedAt = grade.calculatedAt AND latest.id > grade.id)
                )
            )
            """)
    List<Grade> findLatestByCompanyIds(@Param("companyIds") Collection<Long> companyIds);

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
}
