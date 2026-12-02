package wonit.chainone.backend.domain.operations;

import java.time.LocalDateTime;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;

public record EmployeeLogResponse(Long logId, LocalDateTime createdAt, String employeeName,
                                  EmployeeRole employeeRole, LogActionType actionType, LogOutcome outcome,
                                  String content, String target, String reason) {
    public static EmployeeLogResponse of(Log log, String target) {
        String action = switch (log.getActionType()) {
            case VIEW_EVALUATION -> "조회";
            case APPROVE -> "승인";
            case REJECT -> "반려";
            case UNLOCK -> "잠금 해제";
            case SETTINGS_UPDATE -> "설정값 저장";
        };
        String content = log.getTargetType() == null ? action : switch (log.getTargetType()) {
            case COMPANY_SIGNUP -> "기업 가입 신청 " + action;
            case COMPANY_ACCOUNT -> "기업 계정 " + action;
        };
        var employee = log.getEmployee();
        return new EmployeeLogResponse(log.getId(), log.getCreatedAt(), employee.getName(), employee.getRole(),
                log.getActionType(), log.getOutcome(), content, target, log.getReason());
    }
}
