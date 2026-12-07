package wonit.chainone.backend.domain.log.repository;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;

public interface LogRepository extends JpaRepository<Log, Long> {

    /**
     * 처리 종류가 같은 기록을 최근 순으로 조회합니다.
     * 조건 값이 null이면 그 조건은 적용하지 않습니다. to는 포함하지 않는 끝 시각입니다.
     */
    @Query("""
            SELECT actionLog FROM Log actionLog
            JOIN FETCH actionLog.company company
            LEFT JOIN FETCH actionLog.employee employee
            WHERE actionLog.actionType = :actionType
            AND (:companyName IS NULL OR company.companyName LIKE CONCAT('%', :companyName, '%'))
            AND (:employeeName IS NULL OR employee.name LIKE CONCAT('%', :employeeName, '%'))
            AND (:from IS NULL OR actionLog.createdAt >= :from)
            AND (:to IS NULL OR actionLog.createdAt < :to)
            ORDER BY actionLog.createdAt DESC, actionLog.id DESC
            """)
    List<Log> searchByActionType(
            @Param("actionType") LogActionType actionType,
            @Param("companyName") String companyName,
            @Param("employeeName") String employeeName,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to
    );

    @Query("""
            select l from Log l join fetch l.employee
            where l.targetId = :applicationId
              and l.actionType in (wonit.chainone.backend.domain.log.enums.LogActionType.APPROVE,
                                   wonit.chainone.backend.domain.log.enums.LogActionType.REJECT)
              and l.outcome = wonit.chainone.backend.domain.log.enums.LogOutcome.SUCCESS
            order by l.createdAt desc, l.id desc
            """)
    List<Log> findDecisions(@Param("applicationId") Long applicationId, Pageable pageable);

    @Query("""
            select l from Log l where l.employee.id = :employeeId
            order by l.createdAt desc, l.id desc
            """)
    List<Log> findRecentByEmployee(@Param("employeeId") Long employeeId, Pageable pageable);

    @Query("""
            select l from Log l left join fetch l.company
            where l.employee.id = :employeeId
              and l.actionType <> wonit.chainone.backend.domain.log.enums.LogActionType.READ_MESSAGE
              and (:since is null or l.createdAt >= :since)
            order by l.createdAt desc, l.id desc
            """)
    // 알림 읽음(READ_MESSAGE)은 내 처리 기록에 넣지 않는다
    List<Log> findMyLogs(@Param("employeeId") Long employeeId,
                         @Param("since") LocalDateTime since,
                         Pageable pageable);

    // 대상(대출·경보 등)별 처리 기록. 최근 것부터
    @Query("""
            select l from Log l left join fetch l.employee
            where l.actionType = :actionType and l.targetId in :targetIds
            order by l.createdAt desc, l.id desc
            """)
    List<Log> findByActionTypeAndTargetIds(@Param("actionType") LogActionType actionType,
                                           @Param("targetIds") Collection<Long> targetIds);

    @Query("""
            select count(l) from Log l
            where l.actionType = :actionType and l.createdAt >= :since
            """)
    long countByActionTypeSince(@Param("actionType") LogActionType actionType,
                                @Param("since") LocalDateTime since);

    @Query("""
            select count(l) from Log l
            where l.employee.id = :employeeId
              and l.createdAt >= :fromAt and l.createdAt < :untilAt
            """)
    long countTodayProcessed(@Param("employeeId") Long employeeId,
                             @Param("fromAt") LocalDateTime fromAt,
                             @Param("untilAt") LocalDateTime untilAt);
}