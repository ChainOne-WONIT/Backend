package wonit.chainone.backend.domain.employee.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Component;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Component
@RequiredArgsConstructor
public class CurrentEmployeeProvider {
    private static final String SUBJECT_PREFIX = "EMPLOYEE:";

    private final EmployeeRepository employeeRepository;

    public Employee require(Jwt jwt) {
        if (jwt == null || !"EMPLOYEE".equals(jwt.getClaimAsString("accountType"))) {
            throw new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED);
        }
        String subject = jwt.getSubject();
        if (subject == null || !subject.matches("EMPLOYEE:[1-9][0-9]*")) {
            throw new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED);
        }
        try {
            Long employeeId = Long.valueOf(subject.substring(SUBJECT_PREFIX.length()));
            return employeeRepository.findById(employeeId)
                    .orElseThrow(() -> new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED));
        } catch (NumberFormatException e) {
            throw new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED);
        }
    }
}
