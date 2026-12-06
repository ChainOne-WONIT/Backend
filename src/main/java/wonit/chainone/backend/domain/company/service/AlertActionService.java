package wonit.chainone.backend.domain.company.service;

import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.dto.response.AlertActionResponse;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.exception.LoanMonitoringErrorCode;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 경보 조치 기록. 경보 조치 테이블이 없어 log(action_type = ALERT_ACTION, target_id = 경보 ID,
 * reason = 조치 종류)에 남긴다. 경보는 자동으로 한도를 줄이거나 대출을 막지 않는다.
 */
@Service
@RequiredArgsConstructor
public class AlertActionService {
    static final List<String> ACTION_TYPES = List.of("관찰 강화", "거래처 통지", "담당자 면담", "조치 완료");

    private final AlertRepository alertRepository;
    private final LogRepository logRepository;
    private final EmployeeResolver employeeResolver;

    @Transactional
    public AlertActionResponse record(Long alertId, String actionType, Jwt jwt) {
        Employee employee = employeeResolver.require(jwt);
        String action = actionType == null ? "" : actionType.trim();
        if (!ACTION_TYPES.contains(action)) {
            throw new GeneralException(LoanMonitoringErrorCode.INVALID_ALERT_ACTION);
        }
        Alert alert = alertRepository.findWithCompanyById(alertId)
                .orElseThrow(() -> new GeneralException(LoanMonitoringErrorCode.ALERT_NOT_FOUND));
        if (!alert.isActive(LocalDateTime.now())) {
            throw new GeneralException(LoanMonitoringErrorCode.ALERT_ENDED);
        }
        Log log = logRepository.saveAndFlush(Log.builder()
                .actionType(LogActionType.ALERT_ACTION)
                .outcome(LogOutcome.SUCCESS)
                .reason(action)
                .targetId(alert.getId())
                .company(alert.getCompany())
                .employee(employee)
                .build());
        return new AlertActionResponse(alert.getId(), action, employee.getName(), log.getCreatedAt());
    }
}
