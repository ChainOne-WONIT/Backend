package wonit.chainone.backend.domain.operations;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.service.EmployeeOperationsAccess;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
public class EmployeeOperationsService {
    private final EmployeeOperationsAccess access;
    private final JdbcClient jdbcClient;

    @Transactional(readOnly = true)
    public List<EmployeeLogResponse> findLogs(Jwt jwt, LocalDate from, LocalDate to, String employeeName,
                                               LogActionType actionType, String target, Integer size) {
        access.requireAdmin(jwt);
        if ((size != null && size <= 0) || (from != null && to != null && from.isAfter(to))) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        String targetLabel = "trim(concat_ws(' ', l.target_id, c.company_name))";
        String sql = """
                select l.log_id, l.created_at, e.name, e.role, l.action_type, l.outcome, l.reason, %s as target_label
                from log l
                join employee e on e.employee_id = l.employee_id
                left join company c on c.company_id = l.company_id
                where locate(lower(:employeeName), lower(coalesce(e.name, ''))) > 0
                  and locate(lower(:target), lower(%s)) > 0
                """.formatted(targetLabel, targetLabel);
        if (from != null) sql += " and l.created_at >= :start";
        if (to != null) sql += " and l.created_at < :end";
        if (actionType != null) sql += " and l.action_type = :actionType";
        sql += " order by l.created_at desc, l.log_id desc";
        if (size != null) sql += " limit :size";

        var query = jdbcClient.sql(sql).param("employeeName", employeeName.strip()).param("target", target.strip());
        if (from != null) query.param("start", from.atStartOfDay());
        if (to != null) query.param("end", to.plusDays(1).atStartOfDay());
        if (actionType != null) query.param("actionType", actionType.name());
        if (size != null) query.param("size", size);
        return query.query((row, rowNum) -> {
            String role = row.getString("role");
            return EmployeeLogResponse.of(
                    row.getLong("log_id"), row.getObject("created_at", LocalDateTime.class), row.getString("name"),
                    role == null ? null : EmployeeRole.valueOf(role),
                    LogActionType.valueOf(row.getString("action_type")), LogOutcome.valueOf(row.getString("outcome")),
                    row.getString("target_label"), row.getString("reason"));
        }).list();
    }
}
