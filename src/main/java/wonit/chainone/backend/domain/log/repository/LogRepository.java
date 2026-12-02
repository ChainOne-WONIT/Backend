package wonit.chainone.backend.domain.log.repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Collection;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogTargetType;

public interface LogRepository extends JpaRepository<Log, Long> {
    @Query("""
            select l from Log l left join fetch l.employee
            where l.company.id in :companyIds and l.targetId = l.company.id
              and l.targetType = :targetType
              and l.outcome = wonit.chainone.backend.domain.log.enums.LogOutcome.SUCCESS
              and l.actionType in (wonit.chainone.backend.domain.log.enums.LogActionType.APPROVE,
                                   wonit.chainone.backend.domain.log.enums.LogActionType.REJECT)
              and not exists (
                  select newer.id from Log newer
                  where newer.company.id = l.company.id and newer.targetId = newer.company.id
                    and newer.targetType = :targetType
                    and newer.outcome = wonit.chainone.backend.domain.log.enums.LogOutcome.SUCCESS
                    and newer.actionType in (wonit.chainone.backend.domain.log.enums.LogActionType.APPROVE,
                                            wonit.chainone.backend.domain.log.enums.LogActionType.REJECT)
                    and (newer.createdAt > l.createdAt
                         or (newer.createdAt = l.createdAt and newer.id > l.id))
              )
            """)
    List<Log> findLatestSignupDecisions(@Param("companyIds") Collection<Long> companyIds,
            @Param("targetType") LogTargetType targetType);

    @Query("""
            select l from Log l where l.employee.id = :employeeId
            order by l.createdAt desc, l.id desc
            """)
    List<Log> findRecentByEmployee(@Param("employeeId") Long employeeId, Pageable pageable);

    @Query("""
            select count(l) from Log l
            where l.employee.id = :employeeId
              and l.createdAt >= :fromAt and l.createdAt < :untilAt
              and l.outcome = wonit.chainone.backend.domain.log.enums.LogOutcome.SUCCESS
              and l.actionType in (wonit.chainone.backend.domain.log.enums.LogActionType.APPROVE,
                                   wonit.chainone.backend.domain.log.enums.LogActionType.REJECT)
            """)
    long countTodayProcessed(@Param("employeeId") Long employeeId,
                             @Param("fromAt") LocalDateTime fromAt,
                             @Param("untilAt") LocalDateTime untilAt);
}
