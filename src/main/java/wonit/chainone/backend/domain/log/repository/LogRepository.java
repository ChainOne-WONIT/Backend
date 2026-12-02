package wonit.chainone.backend.domain.log.repository;

import java.time.LocalDateTime;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.log.entity.Log;

public interface LogRepository extends JpaRepository<Log, Long> {
    @Query("""
            select l from Log l where l.employee.id = :employeeId
            order by l.createdAt desc, l.id desc
            """)
    List<Log> findRecentByEmployee(@Param("employeeId") Long employeeId, Pageable pageable);

    @Query("""
            select l from Log l left join fetch l.company
            where l.employee.id = :employeeId
              and (:since is null or l.createdAt >= :since)
            order by l.createdAt desc, l.id desc
            """)
    List<Log> findMyLogs(@Param("employeeId") Long employeeId,
                         @Param("since") LocalDateTime since,
                         Pageable pageable);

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
