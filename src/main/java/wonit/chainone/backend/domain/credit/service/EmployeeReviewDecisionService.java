package wonit.chainone.backend.domain.credit.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.ReviewResult;
import wonit.chainone.backend.domain.credit.exception.ReviewDecisionErrorCode;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 한도 심사 판정 확정·신보 자료 전송.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class EmployeeReviewDecisionService {
    private final LimitApplicationRepository applicationRepository;
    private final LogRepository logRepository;
    private final EmployeeResolver employeeResolver;

    public record DecisionResult(Long applicationId, String status, ReviewResult reviewResult, String excludeReason) {
    }

    /**
     * 판정 확정. 통과는 신보 결과 대기, 제외는 은행 심사 제외로 바꾼다.
     * 시스템 판정과 다르게 확정할 때는 사유가 필요하다. 처리 기록은 APPROVE(통과)·REJECT(제외)로 남긴다.
     */
    @Transactional
    public DecisionResult decide(Long applicationId, ReviewResult result, String reason, Jwt jwt) {
        Employee employee = employeeResolver.require(jwt);
        LimitApplication application = findForUpdate(applicationId);
        String trimmed = reason == null || reason.isBlank() ? null : reason.trim();
        if (application.getSystemResult() != null && application.getSystemResult() != result && trimmed == null) {
            throw new GeneralException(ReviewDecisionErrorCode.REASON_REQUIRED);
        }
        if (result == ReviewResult.EXCLUDE && trimmed == null) {
            trimmed = "은행 심사 제외";
        }
        application.decide(result, trimmed);
        logRepository.save(Log.builder()
                .actionType(result == ReviewResult.PASS ? LogActionType.APPROVE : LogActionType.REJECT)
                .outcome(LogOutcome.SUCCESS)
                .reason(trimmed)
                .targetId(application.getId())
                .company(application.getSupplierCompany())
                .employee(employee)
                .build());
        return result(application);
    }

    @Transactional
    public DecisionResult sendToGuarantee(Long applicationId, Jwt jwt) {
        Employee employee = employeeResolver.require(jwt);
        LimitApplication application = findForUpdate(applicationId);
        application.sendToGuarantee();
        logRepository.save(Log.builder()
                .actionType(LogActionType.SEND_GUARANTEE)
                .outcome(LogOutcome.SUCCESS)
                .reason("신용보증기금에 기업 데이터 제출")
                .targetId(application.getId())
                .company(application.getSupplierCompany())
                .employee(employee)
                .build());
        return result(application);
    }

    private LimitApplication findForUpdate(Long applicationId) {
        LimitApplication application = applicationRepository.findForGuarantee(applicationId)
                .orElseThrow(() -> new GeneralException(ReviewErrorCode.APPLICATION_NOT_FOUND));
        if (!application.isUnderBankReview()) {
            throw new GeneralException(ReviewDecisionErrorCode.ALREADY_DECIDED);
        }
        return application;
    }

    private static DecisionResult result(LimitApplication application) {
        return new DecisionResult(application.getId(), application.getStatus().name(), application.getReviewResult(),
                application.getExcludeReason());
    }
}
