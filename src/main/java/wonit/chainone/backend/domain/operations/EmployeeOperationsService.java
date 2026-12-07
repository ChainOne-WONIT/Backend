package wonit.chainone.backend.domain.operations;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.service.EmployeeOperationsAccess;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
public class EmployeeOperationsService {
    private static final List<String> LOG_ACTION_NAMES = Arrays.stream(EmployeeOperationsLogAction.values())
            .map(Enum::name)
            .toList();
    // 기록 대상 표시: 대상 ID + 기업명
    private static final String TARGET_LABEL = "trim(concat_ws(' ', l.target_id, c.company_name))";
    private static final String SELECT_LOGS = """
            select l.id as log_id, l.created_at, e.name, e.role, l.action_type, l.outcome, l.reason, %s as target_label
            from log l
            join employee e on e.id = l.employee_id
            left join company c on c.id = l.company_id
            """.formatted(TARGET_LABEL);

    private final EmployeeOperationsAccess access;
    private final JdbcClient jdbcClient;

    @Transactional(readOnly = true)
    public List<EmployeeLogResponse> findLogs(Jwt jwt, LocalDate from, LocalDate to, String employeeName,
                                               EmployeeOperationsLogAction actionType, String target, Integer size) {
        access.requireAdmin(jwt);
        if ((size != null && size <= 0) || (from != null && to != null && from.isAfter(to))) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        String sql = SELECT_LOGS + """
                where locate(lower(:employeeName), lower(coalesce(e.name, ''))) > 0
                  and locate(lower(:target), lower(%s)) > 0
                  and l.action_type in (:actionTypes)
                """.formatted(TARGET_LABEL);
        if (from != null) sql += " and l.created_at >= :start";
        if (to != null) sql += " and l.created_at < :end";
        sql += " order by l.created_at desc, l.id desc";
        if (size != null) sql += " limit :size";

        var query = jdbcClient.sql(sql)
                .param("employeeName", employeeName.strip())
                .param("target", target.strip())
                .param("actionTypes", actionType == null ? LOG_ACTION_NAMES : List.of(actionType.name()));
        if (from != null) query.param("start", from.atStartOfDay());
        if (to != null) query.param("end", to.plusDays(1).atStartOfDay());
        if (size != null) query.param("size", size);
        return query.query(EmployeeOperationsService::toResponse).list();
    }

    /**
     * 내 처리·조회 기록: 운영의 처리·조회 기록과 같은 기록(같은 종류·같은 내용)을 로그인한 직원 본인 것만.
     * 심사·여신·운영 누구나 볼 수 있다. since가 있으면 그 시각 이후, 최근 순.
     */
    @Transactional(readOnly = true)
    public List<EmployeeLogResponse> findMyLogs(Jwt jwt, LocalDateTime since, Integer size) {
        long employeeId = access.requireEmployee(jwt);
        if (size != null && size <= 0) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        String sql = SELECT_LOGS + " where l.employee_id = :employeeId and l.action_type in (:actionTypes)";
        if (since != null) sql += " and l.created_at >= :since";
        sql += " order by l.created_at desc, l.id desc";
        if (size != null) sql += " limit :size";

        var query = jdbcClient.sql(sql)
                .param("employeeId", employeeId)
                .param("actionTypes", LOG_ACTION_NAMES);
        if (since != null) query.param("since", since);
        if (size != null) query.param("size", size);
        return query.query(EmployeeOperationsService::toResponse).list();
    }

    private static EmployeeLogResponse toResponse(ResultSet row, int rowNum) throws SQLException {
        String role = row.getString("role");
        var action = EmployeeOperationsLogAction.valueOf(row.getString("action_type"));
        return new EmployeeLogResponse(
                row.getLong("log_id"), row.getObject("created_at", LocalDateTime.class), row.getString("name"),
                role == null ? null : EmployeeRole.valueOf(role),
                action, LogOutcome.valueOf(row.getString("outcome")),
                action.label(), row.getString("target_label"), row.getString("reason"));
    }
}
