package wonit.chainone.backend.domain.log.repository;

import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.log.entity.Log;

/**
 * 공지(action_type NOTICE)와 알림 읽음(action_type READ_MESSAGE) 기록 조회.
 * log 테이블이 알림·공지 저장에 맞게 바뀌기 전까지 log를 그대로 쓴다.
 */
public interface MessageLogRepository extends Repository<Log, Long> {
    @Query("""
            select l from Log l
            left join fetch l.employee left join fetch l.company
            where l.actionType = wonit.chainone.backend.domain.log.enums.LogActionType.NOTICE
              and l.outcome = wonit.chainone.backend.domain.log.enums.LogOutcome.SUCCESS
            order by l.createdAt desc, l.id desc
            """)
    List<Log> findNotices();

    @Query("""
            select count(l) > 0 from Log l
            where l.id = :id
              and l.actionType = wonit.chainone.backend.domain.log.enums.LogActionType.NOTICE
              and l.outcome = wonit.chainone.backend.domain.log.enums.LogOutcome.SUCCESS
            """)
    boolean existsNotice(@Param("id") Long id);

    @Query("""
            select l.reason from Log l
            where l.employee.id = :employeeId
              and l.actionType = wonit.chainone.backend.domain.log.enums.LogActionType.READ_MESSAGE
            """)
    List<String> findReadMessageIds(@Param("employeeId") Long employeeId);

    @Query("""
            select count(l) > 0 from Log l
            where l.employee.id = :employeeId
              and l.actionType = wonit.chainone.backend.domain.log.enums.LogActionType.READ_MESSAGE
              and l.reason = :messageId
            """)
    boolean existsRead(@Param("employeeId") Long employeeId, @Param("messageId") String messageId);
}
