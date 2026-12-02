package wonit.chainone.backend.domain.employee.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Component
@RequiredArgsConstructor
public class EmployeeOperationsAccess {
    private final EmployeeRepository employeeRepository;

    public Employee requireAdmin(Jwt jwt) {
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
        return employeeRepository.findById(employeeId)
                .filter(employee -> employee.getRole() == EmployeeRole.ADMIN)
                .orElseThrow(() -> new GeneralException(AuthErrorCode.ACCESS_DENIED));
    }
}
