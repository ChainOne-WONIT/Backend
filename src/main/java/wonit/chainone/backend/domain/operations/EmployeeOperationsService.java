package wonit.chainone.backend.domain.operations;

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

    private final EmployeeOperationsAccess access;
    private final JdbcClient jdbcClient;

    @Transactional(readOnly = true)
    public List<EmployeeLogResponse> findLogs(Jwt jwt, LocalDate from, LocalDate to, String employeeName,
                                               EmployeeOperationsLogAction actionType, String target, Integer size) {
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
                  and l.action_type in (:actionTypes)
                """.formatted(targetLabel, targetLabel);
        if (from != null) sql += " and l.created_at >= :start";
        if (to != null) sql += " and l.created_at < :end";
        sql += " order by l.created_at desc, l.log_id desc";
        if (size != null) sql += " limit :size";

        var query = jdbcClient.sql(sql)
                .param("employeeName", employeeName.strip())
                .param("target", target.strip())
                .param("actionTypes", actionType == null ? LOG_ACTION_NAMES : List.of(actionType.name()));
        if (from != null) query.param("start", from.atStartOfDay());
        if (to != null) query.param("end", to.plusDays(1).atStartOfDay());
        if (size != null) query.param("size", size);
        return query.query((row, rowNum) -> {
            String role = row.getString("role");
            var action = EmployeeOperationsLogAction.valueOf(row.getString("action_type"));
            return new EmployeeLogResponse(
                    row.getLong("log_id"), row.getObject("created_at", LocalDateTime.class), row.getString("name"),
                    role == null ? null : EmployeeRole.valueOf(role),
                    action, LogOutcome.valueOf(row.getString("outcome")),
                    action.label(), row.getString("target_label"), row.getString("reason"));
        }).list();
    }
}
