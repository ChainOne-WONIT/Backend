package wonit.chainone.backend.domain.credit.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.credit.dto.request.GuaranteeResultRequest;
import wonit.chainone.backend.domain.credit.dto.response.GuaranteeResultResponse;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.exception.GuaranteeErrorCode;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.enums.EmployeeRole;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Service
public class GuaranteeResultService {
    private final LimitApplicationRepository applicationRepository;
    private final CreditLimitRepository creditLimitRepository;
    private final LogRepository logRepository;
    private final EmployeeRepository employeeRepository;
    private final BigDecimal guaranteeSupplyTotal;

    public GuaranteeResultService(
            LimitApplicationRepository applicationRepository,
            CreditLimitRepository creditLimitRepository,
            LogRepository logRepository,
            EmployeeRepository employeeRepository,
            @Value("${GUARANTEE_SUPPLY_TOTAL:}") String guaranteeSupplyTotal
    ) {
        this.applicationRepository = applicationRepository;
        this.creditLimitRepository = creditLimitRepository;
        this.logRepository = logRepository;
        this.employeeRepository = employeeRepository;
        this.guaranteeSupplyTotal = guaranteeSupplyTotal == null || guaranteeSupplyTotal.isBlank()
                ? null : new BigDecimal(guaranteeSupplyTotal.trim());
    }

    @Transactional
    public GuaranteeResultResponse record(Long applicationId, GuaranteeResultRequest request, Jwt jwt) {
        Employee reviewer = requireReviewer(jwt);
        boolean approved = Boolean.TRUE.equals(request.approved());
        LocalDate today = LocalDate.now();
        LocalDate startDate = request.startDate() == null ? today : request.startDate();
        if (approved) {
            validateApproval(request.approvedAmount(), startDate, request.endDate(), today);
        }
        String reason = request.reason() == null || request.reason().isBlank() ? null : request.reason().trim();

        LimitApplication application = applicationRepository.findForGuarantee(applicationId)
                .orElseThrow(() -> new GeneralException(GuaranteeErrorCode.LIMIT_APPLICATION_NOT_FOUND));
        if (application.getStatus() != LimitApplicationStatus.PENDING_GUARANTEE) {
            throw new GeneralException(GuaranteeErrorCode.NOT_PENDING_GUARANTEE);
        }

        GuaranteeResultResponse response;
        if (approved) {
            requireSupplyCapacity(request.approvedAmount(), today);
            application.applyGuaranteeResult(true);
            CreditLimit limit = creditLimitRepository.save(CreditLimit.builder()
                    .limitApplication(application)
                    .approvedAmount(request.approvedAmount())
                    .usedAmount(BigDecimal.ZERO)
                    .startDate(startDate)
                    .endDate(request.endDate())
                    .build());
            response = GuaranteeResultResponse.approved(application.getId(), limit);
        } else {
            application.applyGuaranteeResult(false);
            response = GuaranteeResultResponse.rejected(application.getId());
        }

        logRepository.save(Log.builder()
                .actionType(approved ? LogActionType.APPROVE : LogActionType.REJECT)
                .outcome(LogOutcome.SUCCESS)
                .reason(reason)
                .targetId(application.getId())
                .company(application.getSupplierCompany())
                .employee(reviewer)
                .build());
        return response;
    }

    private void validateApproval(BigDecimal amount, LocalDate startDate, LocalDate endDate, LocalDate today) {
        if (amount == null || amount.signum() <= 0) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER, "승인이면 approvedAmount(0보다 큰 금액)가 필요합니다.");
        }
        if (endDate == null) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER, "승인이면 endDate(보증 만료일)가 필요합니다.");
        }
        if (endDate.isBefore(startDate) || endDate.isBefore(today)) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER, "보증 만료일은 시작일과 오늘 이후여야 합니다.");
        }
    }

    private void requireSupplyCapacity(BigDecimal amount, LocalDate today) {
        if (guaranteeSupplyTotal == null) {
            return;
        }
        BigDecimal approvedTotal = creditLimitRepository.sumActiveApprovedAmount(today);
        if (approvedTotal.add(amount).compareTo(guaranteeSupplyTotal) > 0) {
            throw new GeneralException(GuaranteeErrorCode.GUARANTEE_SUPPLY_EXCEEDED);
        }
    }

    private Employee requireReviewer(Jwt jwt) {
        if (jwt == null || !"EMPLOYEE".equals(jwt.getClaimAsString("accountType"))) {
            throw new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED);
        }
        String subject = jwt.getSubject();
        if (subject == null || !subject.matches("EMPLOYEE:[1-9][0-9]{0,18}")) {
            throw new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED);
        }
        Employee employee;
        try {
            employee = employeeRepository.findById(Long.valueOf(subject.substring("EMPLOYEE:".length())))
                    .orElseThrow(() -> new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED));
        } catch (NumberFormatException e) {
            throw new GeneralException(ReviewErrorCode.EMPLOYEE_ACCESS_DENIED);
        }
        if (employee.getRole() != EmployeeRole.REVIEWER) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        return employee;
    }
}
