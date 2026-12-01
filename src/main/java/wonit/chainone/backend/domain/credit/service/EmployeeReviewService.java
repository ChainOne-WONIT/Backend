package wonit.chainone.backend.domain.credit.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.dto.request.ReviewViewRequest;
import wonit.chainone.backend.domain.credit.dto.response.ReviewApplicationDetailResponse;
import wonit.chainone.backend.domain.credit.dto.response.ReviewApplicationPageResponse;
import wonit.chainone.backend.domain.credit.dto.response.ReviewApplicationSummary;
import wonit.chainone.backend.domain.credit.dto.response.ReviewDashboardResponse;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.loan.repository.LoanRepaymentRepository;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@Transactional(readOnly = true)
public class EmployeeReviewService {
    private static final List<LimitApplicationStatus> PENDING_STATUSES = List.of(
            LimitApplicationStatus.SUBMITTED,
            LimitApplicationStatus.REVIEWING,
            LimitApplicationStatus.PENDING_GUARANTEE);

    private final LimitApplicationRepository applicationRepository;
    private final GradeRepository gradeRepository;
    private final AlertRepository alertRepository;
    private final CreditLimitRepository creditLimitRepository;
    private final LoanRepository loanRepository;
    private final LoanRepaymentRepository repaymentRepository;
    private final LogRepository logRepository;
    private final EmployeeRepository employeeRepository;
    private final CompanyRepository companyRepository;
    private final BigDecimal guaranteeSupplyTotal;

    public EmployeeReviewService(
            LimitApplicationRepository applicationRepository,
            GradeRepository gradeRepository,
            AlertRepository alertRepository,
            CreditLimitRepository creditLimitRepository,
            LoanRepository loanRepository,
            LoanRepaymentRepository repaymentRepository,
            LogRepository logRepository,
            EmployeeRepository employeeRepository,
            CompanyRepository companyRepository,
            @Value("${GUARANTEE_SUPPLY_TOTAL:}") String guaranteeSupplyTotal
    ) {
        this.applicationRepository = applicationRepository;
        this.gradeRepository = gradeRepository;
        this.alertRepository = alertRepository;
        this.creditLimitRepository = creditLimitRepository;
        this.loanRepository = loanRepository;
        this.repaymentRepository = repaymentRepository;
        this.logRepository = logRepository;
        this.employeeRepository = employeeRepository;
        this.companyRepository = companyRepository;
        this.guaranteeSupplyTotal = guaranteeSupplyTotal.isBlank() ? null : new BigDecimal(guaranteeSupplyTotal);
    }

    public ReviewDashboardResponse dashboard(LocalDate from, LocalDate to, String companyName, Jwt jwt) {
        Employee employee = requireEmployee(jwt);
        SearchRange range = searchRange(from, to, companyName);
        LocalDateTime now = LocalDateTime.now();

        Map<LimitApplicationStatus, Long> counts = new EnumMap<>(LimitApplicationStatus.class);
        for (Object[] row : applicationRepository.countByStatusForDashboard(
                range.fromAt(), range.untilAt(), range.companyName())) {
            counts.put((LimitApplicationStatus) row[0], ((Number) row[1]).longValue());
        }
        long rejected = count(counts, LimitApplicationStatus.BANK_REJECTED)
                + count(counts, LimitApplicationStatus.GUARANTEE_REJECTED);
        ReviewDashboardResponse.StatusCounts statusCounts = new ReviewDashboardResponse.StatusCounts(
                counts.values().stream().mapToLong(Long::longValue).sum(),
                count(counts, LimitApplicationStatus.SUBMITTED),
                count(counts, LimitApplicationStatus.REVIEWING),
                count(counts, LimitApplicationStatus.PENDING_GUARANTEE),
                count(counts, LimitApplicationStatus.APPROVED),
                rejected);
        LocalDate today = now.toLocalDate();
        ReviewDashboardResponse.WorkQueueCounts workQueueCounts = new ReviewDashboardResponse.WorkQueueCounts(
                loanRepository.countByReviewStatus(LoanReviewStatus.PENDING),
                companyRepository.countByStatus(CompanyStatus.PENDING),
                alertRepository.countActiveCompanies(now),
                logRepository.countTodayProcessed(employee.getId(), today.atStartOfDay(),
                        today.plusDays(1).atStartOfDay()));

        List<LimitApplication> pending = applicationRepository.findPendingPreview(
                PENDING_STATUSES, range.fromAt(), range.untilAt(), range.companyName(), PageRequest.of(0, 3));
        Map<Long, GradeStatus> pendingGrades = latestGrades(
                pending.stream().map(a -> a.getSupplierCompany().getId()).toList());
        List<ReviewApplicationSummary> pendingItems = pending.stream()
                .map(a -> summary(a, pendingGrades)).toList();

        List<Alert> activeAlerts = alertRepository.findActivePreview(now, PageRequest.of(0, 3));
        Map<Long, GradeStatus> riskGrades = latestGrades(
                activeAlerts.stream().map(a -> a.getCompany().getId()).toList());
        List<ReviewDashboardResponse.RiskCompany> riskCompanies = activeAlerts.stream()
                .map(alert -> new ReviewDashboardResponse.RiskCompany(
                        alert.getCompany().getId(), alert.getCompany().getCompanyName(),
                        alert.getTotalScore(), riskGrades.get(alert.getCompany().getId()), alert.getReasons()))
                .toList();

        BigDecimal approvedTotal = creditLimitRepository.sumActiveApprovedAmount(today);
        BigDecimal usedTotal = creditLimitRepository.sumActiveUsedAmount(today);
        BigDecimal outstandingPrincipal = loanRepository.sumExecutedPrincipal()
                .subtract(repaymentRepository.sumRepaidPrincipal());
        ReviewDashboardResponse.Capacity capacity = new ReviewDashboardResponse.Capacity(
                "KRW", guaranteeSupplyTotal, approvedTotal, usedTotal, outstandingPrincipal,
                guaranteeSupplyTotal == null ? null : guaranteeSupplyTotal.subtract(approvedTotal));

        List<ReviewDashboardResponse.RecentAction> recentActions = logRepository.findRecentByEmployee(
                employee.getId(), PageRequest.of(0, 5)).stream()
                .map(log -> new ReviewDashboardResponse.RecentAction(
                        log.getId(), log.getCreatedAt(), log.getActionType(), log.getTargetId(), log.getReason()))
                .toList();
        return new ReviewDashboardResponse(now, statusCounts, workQueueCounts,
                pendingItems, riskCompanies, capacity, recentActions);
    }

    public ReviewApplicationPageResponse applications(
            LocalDate from, LocalDate to, String companyName, LimitApplicationStatus status,
            int page, int size, Jwt jwt
    ) {
        requireEmployee(jwt);
        SearchRange range = searchRange(from, to, companyName);
        Page<LimitApplication> result = applicationRepository.search(
                range.fromAt(), range.untilAt(), range.companyName(), status,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        Map<Long, GradeStatus> grades = latestGrades(result.getContent().stream()
                .map(a -> a.getSupplierCompany().getId()).toList());
        return new ReviewApplicationPageResponse(
                result.getContent().stream().map(a -> summary(a, grades)).toList(),
                result.getTotalElements(), result.getNumber(), result.getSize(), result.getTotalPages());
    }

    @Transactional
    public ReviewApplicationDetailResponse viewApplication(Long applicationId, ReviewViewRequest request, Jwt jwt) {
        Employee employee = requireEmployee(jwt);
        LimitApplication application = applicationRepository.findDetailById(applicationId)
                .orElseThrow(() -> new GeneralException(ReviewErrorCode.APPLICATION_NOT_FOUND));
        String detail = request.detailReason() == null ? "" : request.detailReason().trim();
        String reason = request.reasonCode().name() + (detail.isEmpty() ? "" : ": " + detail);
        logRepository.saveAndFlush(Log.builder()
                .actionType(LogActionType.VIEW_EVALUATION)
                .outcome(LogOutcome.SUCCESS)
                .reason(reason)
                .targetId(applicationId)
                .company(application.getSupplierCompany())
                .employee(employee)
                .build());
        return detail(application);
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

    private SearchRange searchRange(LocalDate from, LocalDate to, String companyName) {
        if (from != null && to != null && from.isAfter(to)) {
            throw new GeneralException(ReviewErrorCode.INVALID_DATE_RANGE);
        }
        return new SearchRange(from == null ? null : from.atStartOfDay(),
                to == null ? null : to.plusDays(1).atStartOfDay(),
                companyName == null || companyName.isBlank() ? null : companyName.trim());
    }

    private Map<Long, GradeStatus> latestGrades(List<Long> companyIds) {
        if (companyIds.isEmpty()) {
            return Map.of();
        }
        return gradeRepository.findRecentForCompanies(companyIds).stream()
                .collect(Collectors.toMap(g -> g.getCompany().getId(), Grade::getGradeStatus,
                        (first, ignored) -> first));
    }

    private ReviewApplicationSummary summary(LimitApplication application, Map<Long, GradeStatus> grades) {
        return new ReviewApplicationSummary(
                application.getId(), application.getApplicationNumber(),
                application.getSupplierCompany().getId(), application.getSupplierCompany().getCompanyName(),
                application.getBuyerCompany().getCompanyName(), application.getCreatedAt(),
                grades.get(application.getSupplierCompany().getId()), application.getStatus());
    }

    private ReviewApplicationDetailResponse detail(LimitApplication application) {
        CreditInfo creditInfo = application.getCreditInfo();
        return new ReviewApplicationDetailResponse(
                application.getId(), application.getApplicationNumber(), application.getCreatedAt(),
                application.getStatus(), application.getSystemResult(), application.getReviewResult(),
                companyInfo(application.getSupplierCompany()), companyInfo(application.getBuyerCompany()),
                new ReviewApplicationDetailResponse.CreditSnapshot(
                        creditInfo.getId(), creditInfo.getHasDelinquency(), creditInfo.getHasTaxArrears(),
                        creditInfo.getHasBankruptcy(), creditInfo.getRevenue(), creditInfo.getTotalAssets(),
                        creditInfo.getTotalLiabilities(), creditInfo.getAlertLevel()));
    }

    private ReviewApplicationDetailResponse.CompanyInfo companyInfo(Company company) {
        return new ReviewApplicationDetailResponse.CompanyInfo(
                company.getId(), company.getCompanyName(), company.getBusinessNumber());
    }

    private long count(Map<LimitApplicationStatus, Long> counts, LimitApplicationStatus status) {
        return counts.getOrDefault(status, 0L);
    }

    private record SearchRange(LocalDateTime fromAt, LocalDateTime untilAt, String companyName) {
    }
}
