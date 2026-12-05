package wonit.chainone.backend.domain.operations;

import java.time.LocalDateTime;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.log.enums.LogOutcome;

public record EmployeeLogResponse(Long logId, LocalDateTime createdAt, String employeeName,
                                  EmployeeRole employeeRole, EmployeeOperationsLogAction actionType, LogOutcome outcome,
                                  String content, String target, String reason) {
}
