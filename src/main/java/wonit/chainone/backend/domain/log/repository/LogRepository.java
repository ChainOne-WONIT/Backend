package wonit.chainone.backend.domain.log.repository;

import java.time.LocalDateTime;
import java.util.List;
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
}
