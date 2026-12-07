package wonit.chainone.backend.domain.employee.service;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Component
@RequiredArgsConstructor
public class EmployeeOperationsAccess {
    private final JdbcClient jdbcClient;

    /** 운영(ADMIN) 직원인지 확인하고 직원 ID를 돌려준다. */
    public long requireAdmin(Jwt jwt) {
        if (jwt == null || !"EMPLOYEE".equals(jwt.getClaimAsString("accountType"))
                || !"ADMIN".equals(jwt.getClaimAsString("role"))) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        String subject = jwt.getSubject();
        if (subject == null || !subject.matches("EMPLOYEE:[1-9][0-9]*")) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
        long employeeId;
        try {
            employeeId = Long.parseLong(subject.substring("EMPLOYEE:".length()));
        } catch (NumberFormatException exception) {
            throw new GeneralException(AuthErrorCode.TOKEN_INVALID);
        }
        var role = jdbcClient.sql("select role from employee where id = :employeeId")
                .param("employeeId", employeeId)
                .query(String.class)
                .optional();
        if (role.filter(EmployeeRole.ADMIN.name()::equals).isEmpty()) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        return employeeId;
    }
}
