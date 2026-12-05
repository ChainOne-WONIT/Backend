package wonit.chainone.backend.domain.log.service;

import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.credit.dto.request.ReviewViewReason;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.log.dto.response.EmployeeLogResponse;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class EmployeeLogService {
    // target_id가 한도 신청 ID인 기록 종류
    private static final Set<LogActionType> APPLICATION_ACTIONS = EnumSet.of(
            LogActionType.VIEW_EVALUATION, LogActionType.APPROVE, LogActionType.REJECT);

    private static final Map<ReviewViewReason, String> VIEW_REASON_LABELS = Map.of(
            ReviewViewReason.LIMIT_REVIEW, "한도 심사",
            ReviewViewReason.GUARANTEE_RESULT, "신보 승인 결과 입력",
            ReviewViewReason.FOLLOW_UP, "사후 점검",
            ReviewViewReason.CUSTOMER_INQUIRY, "고객 문의 대응");

    private final LogRepository logRepository;
    private final LimitApplicationRepository limitApplicationRepository;
    private final EmployeeRepository employeeRepository;

    public List<EmployeeLogResponse> myLogs(int size, LocalDateTime since, Jwt jwt) {
        Employee employee = requireEmployee(jwt);
        List<Log> logs = logRepository.findMyLogs(employee.getId(), since, PageRequest.of(0, size));

        Set<Long> applicationIds = logs.stream()
                .filter(log -> APPLICATION_ACTIONS.contains(log.getActionType()) && log.getTargetId() != null)
                .map(Log::getTargetId)
                .collect(Collectors.toSet());
        Map<Long, String> applicationNumbers = applicationIds.isEmpty() ? Map.of()
                : limitApplicationRepository.findAllById(applicationIds).stream()
                        .collect(Collectors.toMap(LimitApplication::getId, LimitApplication::getApplicationNumber));

        return logs.stream()
                .map(log -> new EmployeeLogResponse(log.getId(), log.getCreatedAt(), log.getActionType(),
                        content(log, applicationNumbers)))
                .toList();
    }

    private String content(Log log, Map<Long, String> applicationNumbers) {
        String applicationNumber = APPLICATION_ACTIONS.contains(log.getActionType())
                ? applicationNumbers.get(log.getTargetId()) : null;
        String companyName = log.getCompany() == null ? null : log.getCompany().getCompanyName();
        String subject = Stream.of(applicationNumber, companyName)
                .filter(Objects::nonNull)
                .collect(Collectors.joining(" "));

        String action = switch (log.getActionType()) {
            case VIEW_EVALUATION -> "심사 상세 조회" + reasonSuffix(viewReason(log.getReason()));
            case APPROVE -> "한도 심사 통과로 확정";
            case REJECT -> "한도 심사 반려" + reasonSuffix(log.getReason());
            default -> log.getReason() == null || log.getReason().isBlank()
                    ? log.getActionType().name() : log.getReason();
        };
        return subject.isEmpty() ? action : subject + " · " + action;
    }

    // 조회 기록의 reason은 "LIMIT_REVIEW" 또는 "LIMIT_REVIEW: 상세 사유" 형태로 저장된다
    private String viewReason(String reason) {
        if (reason == null || reason.isBlank()) {
            return null;
        }
        int separator = reason.indexOf(": ");
        String code = separator < 0 ? reason : reason.substring(0, separator);
        String detail = separator < 0 ? "" : reason.substring(separator + 2).trim();
        String label;
        try {
            label = VIEW_REASON_LABELS.get(ReviewViewReason.valueOf(code));
        } catch (IllegalArgumentException e) {
            return reason;
        }
        return detail.isEmpty() ? label : label + " - " + detail;
    }

    private String reasonSuffix(String reason) {
        return reason == null || reason.isBlank() ? "" : " (사유: " + reason + ")";
    }

    private Employee requireEmployee(Jwt jwt) {
        if (jwt == null || !"EMPLOYEE".equals(jwt.getClaimAsString("accountType"))) {
            throw new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED);
        }
        String subject = jwt.getSubject();
        if (subject == null || !subject.matches("EMPLOYEE:[1-9][0-9]*")) {
            throw new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED);
        }
        try {
            Long employeeId = Long.valueOf(subject.substring("EMPLOYEE:".length()));
            return employeeRepository.findById(employeeId)
                    .orElseThrow(() -> new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED));
        } catch (NumberFormatException e) {
            throw new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED);
        }
    }
}
