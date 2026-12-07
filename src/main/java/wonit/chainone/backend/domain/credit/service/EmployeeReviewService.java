package wonit.chainone.backend.domain.credit.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.entity.Alert;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.dto.request.ReviewViewRequest;
import wonit.chainone.backend.domain.credit.dto.response.ReviewApplicationDetailResponse;
import wonit.chainone.backend.domain.credit.dto.response.ReviewApplicationPageResponse;
import wonit.chainone.backend.domain.credit.dto.response.ReviewApplicationSummary;
import wonit.chainone.backend.domain.credit.dto.response.ReviewDashboardApplicationSummary;
import wonit.chainone.backend.domain.credit.dto.response.ReviewDashboardResponse;
import wonit.chainone.backend.domain.credit.entity.ApplicationConsent;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.enums.ReviewStatusGroup;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.credit.repository.ApplicationConsentRepository;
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
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.trade.repository.CreditInfoRepository;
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
    private final ApplicationConsentRepository consentRepository;
    private final AlertRepository alertRepository;
    private final CreditLimitRepository creditLimitRepository;
    private final LoanRepository loanRepository;
    private final LoanRepaymentRepository repaymentRepository;
    private final LogRepository logRepository;
    private final EmployeeRepository employeeRepository;
    private final CompanyRepository companyRepository;
    private final CreditInfoRepository creditInfoRepository;
    private final OrderRepository orderRepository;
    private final BigDecimal guaranteeSupplyTotal;

    public EmployeeReviewService(
            LimitApplicationRepository applicationRepository,
            GradeRepository gradeRepository,
            ApplicationConsentRepository consentRepository,
            AlertRepository alertRepository,
            CreditLimitRepository creditLimitRepository,
            LoanRepository loanRepository,
            LoanRepaymentRepository repaymentRepository,
            LogRepository logRepository,
            EmployeeRepository employeeRepository,
            CompanyRepository companyRepository,
            CreditInfoRepository creditInfoRepository,
            OrderRepository orderRepository,
            @Value("${GUARANTEE_SUPPLY_TOTAL:}") String guaranteeSupplyTotal
    ) {
        this.applicationRepository = applicationRepository;
        this.gradeRepository = gradeRepository;
        this.consentRepository = consentRepository;
        this.alertRepository = alertRepository;
        this.creditLimitRepository = creditLimitRepository;
        this.loanRepository = loanRepository;
        this.repaymentRepository = repaymentRepository;
        this.logRepository = logRepository;
        this.employeeRepository = employeeRepository;
        this.companyRepository = companyRepository;
        this.creditInfoRepository = creditInfoRepository;
        this.orderRepository = orderRepository;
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
        Map<Long, Grade> pendingGrades = latestAnyGrades(
                pending.stream().map(a -> a.getSupplierCompany().getId()).toList());
        List<ReviewDashboardApplicationSummary> pendingItems = pending.stream()
                .map(a -> dashboardSummary(a, pendingGrades, firstApproved(pending))).toList();

        List<Alert> activeAlerts = alertRepository.findActivePreview(now, PageRequest.of(0, 3));
        List<Long> riskCompanyIds = activeAlerts.stream().map(a -> a.getCompany().getId()).toList();
        Map<Long, Grade> riskGrades = latestAnyGrades(riskCompanyIds);
        List<ReviewDashboardResponse.RiskCompany> riskCompanies = activeAlerts.stream()
                .map(alert -> new ReviewDashboardResponse.RiskCompany(
                        alert.getCompany().getId(), alert.getCompany().getCompanyName(),
                        alert.getTotalScore(), riskGrades.containsKey(alert.getCompany().getId())
                                ? riskGrades.get(alert.getCompany().getId()).getGradeStatus() : null,
                        alert.getReasons()))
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
            ReviewStatusGroup group, int page, int size, Jwt jwt
    ) {
        requireEmployee(jwt);
        SearchRange range = searchRange(from, to, companyName);
        List<LimitApplicationStatus> statuses = searchStatuses(status, group);
        if (statuses.isEmpty()) {
            return new ReviewApplicationPageResponse(List.of(), 0, page, size, 0);
        }
        Page<LimitApplication> result = applicationRepository.search(
                range.fromAt(), range.untilAt(), range.companyName(), statuses,
                PageRequest.of(page, size, Sort.by(Sort.Order.desc("createdAt"), Sort.Order.desc("id"))));
        Map<Long, Grade> grades = latestApplicationGrades(result.getContent().stream()
                .map(a -> a.getSupplierCompany().getId()).toList());
        Map<Long, CreditLimit> limits = new HashMap<>();
        if (!result.getContent().isEmpty()) {
            creditLimitRepository.findByLimitApplicationIdIn(result.getContent().stream()
                    .map(LimitApplication::getId).toList())
                    .forEach(limit -> limits.put(limit.getLimitApplication().getId(), limit));
        }
        return new ReviewApplicationPageResponse(
                result.getContent().stream().map(a -> summary(a, grades, limits, firstApproved(result.getContent()))).toList(),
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
        Grade grade = gradeRepository.findRecentForCompanies(List.of(application.getSupplierCompany().getId()))
                .stream().findFirst().orElse(null);
        List<ApplicationConsent> consents = consentRepository.findByApplicationIdWithTerm(applicationId);
        Log decision = logRepository.findDecisions(applicationId, PageRequest.of(0, 1))
                .stream().findFirst().orElse(null);
        return detail(application, grade, consents, decision, reviewKind(application, firstApproved(List.of(application))));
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

    private Map<Long, Grade> latestApplicationGrades(List<Long> companyIds) {
        if (companyIds.isEmpty()) {
            return Map.of();
        }
        return gradeRepository.findRecentForCompanies(companyIds).stream()
                .collect(Collectors.toMap(g -> g.getCompany().getId(), g -> g,
                        (first, ignored) -> first));
    }

    private Map<Long, Grade> latestAnyGrades(List<Long> companyIds) {
        if (companyIds.isEmpty()) {
            return Map.of();
        }
        return gradeRepository.findRecentAnyForCompanies(companyIds).stream()
                .collect(Collectors.toMap(g -> g.getCompany().getId(), g -> g,
                        (first, ignored) -> first));
    }

    /** 업체 ID → 그 업체가 처음 최종 승인받은 신청 ID */
    private Map<Long, Long> firstApproved(List<LimitApplication> applications) {
        List<Long> supplierIds = applications.stream().map(a -> a.getSupplierCompany().getId()).distinct().toList();
        if (supplierIds.isEmpty()) {
            return Map.of();
        }
        Map<Long, Long> result = new HashMap<>();
        for (Object[] row : applicationRepository.findFirstApprovedIds(supplierIds)) {
            result.put((Long) row[0], (Long) row[1]);
        }
        return result;
    }

    /** 이미 최종 승인을 받은 업체가 그 뒤에 낸 신청이면 재심사(RE), 아니면 신규 심사(NEW) */
    private String reviewKind(LimitApplication application, Map<Long, Long> firstApproved) {
        Long approvedId = firstApproved.get(application.getSupplierCompany().getId());
        return approvedId != null && application.getId() > approvedId ? "RE" : "NEW";
    }

    private ReviewDashboardApplicationSummary dashboardSummary(
            LimitApplication application, Map<Long, Grade> grades, Map<Long, Long> firstApproved) {
        Grade grade = grades.get(application.getSupplierCompany().getId());
        return new ReviewDashboardApplicationSummary(
                application.getId(), application.getApplicationNumber(),
                application.getSupplierCompany().getId(), application.getSupplierCompany().getCompanyName(),
                application.getBuyerCompany().getCompanyName(), application.getCreatedAt(),
                grade == null ? null : grade.getGradeStatus(), application.getStatus(),
                reviewKind(application, firstApproved));
    }

    private ReviewApplicationSummary summary(LimitApplication application, Map<Long, Grade> grades,
                                             Map<Long, CreditLimit> limits, Map<Long, Long> firstApproved) {
        Grade grade = grades.get(application.getSupplierCompany().getId());
        CreditLimit limit = limits.get(application.getId());
        return new ReviewApplicationSummary(
                application.getId(), application.getSupplierCompany().getCompanyName(),
                application.getBuyerCompany().getCompanyName(), application.getCreatedAt(),
                grade == null ? null : grade.getDefaultProbability(),
                grade == null ? null : grade.getGradeStatus(), application.getStatus(),
                application.getStatus() == LimitApplicationStatus.APPROVED && limit != null
                        ? limit.getApprovedAmount() : null,
                application.getStatus() == LimitApplicationStatus.APPROVED && limit != null
                        ? limit.getEndDate() : null,
                application.getStatus() == LimitApplicationStatus.BANK_REJECTED
                        || application.getStatus() == LimitApplicationStatus.GUARANTEE_REJECTED
                        ? application.getExcludeReason() : null,
                reviewKind(application, firstApproved));
    }

    private ReviewApplicationDetailResponse detail(
            LimitApplication application, Grade grade, List<ApplicationConsent> consents, Log decision,
            String reviewKind) {
        // 갓 가입한 기업은 신용정보가 없을 수 있다 (점검 항목은 확인 자료 없음으로 보인다)
        CreditInfo creditInfo = application.getCreditInfoId() == null ? null
                : creditInfoRepository.findById(application.getCreditInfoId()).orElse(null);
        Order order = application.getBasisOrderId() == null ? null : orderRepository
                .findById(application.getBasisOrderId()).orElseThrow(() -> new IllegalStateException("Basis order not found"));
        List<String> chainPath = order == null ? List.of() : chainPath(order);
        List<ReviewApplicationDetailResponse.Check> checks = List.of(
                new ReviewApplicationDetailResponse.Check("현재 연체",
                        creditInfo == null ? null : clear(creditInfo.getHasDelinquency()), "신용정보원"),
                new ReviewApplicationDetailResponse.Check("세금 체납",
                        creditInfo == null ? null : clear(creditInfo.getHasTaxArrears()), "국세청"),
                new ReviewApplicationDetailResponse.Check("휴·폐업", null, "국세청"),
                new ReviewApplicationDetailResponse.Check("부도·회생 이력",
                        creditInfo == null ? null
                                : clearEither(creditInfo.getHasBankruptcy(), creditInfo.getHasRehabilitation()),
                        "법원 공고"),
                new ReviewApplicationDetailResponse.Check("수락된 발주",
                        acceptedOrder(order), "발주 상태"));
        LocalDateTime agreedAt = consents.stream().map(ApplicationConsent::getAgreedAt)
                .max(LocalDateTime::compareTo).orElse(null);
        return new ReviewApplicationDetailResponse(
                application.getId(), application.getSupplierCompany().getCompanyName(),
                application.getBuyerCompany().getCompanyName(), application.getCreatedAt(),
                application.getStatus(), new ReviewApplicationDetailResponse.AccountInfo(
                        application.getAccount().getBankCode(), application.getAccount().getAccountCode()),
                consents.size(), agreedAt, checks,
                grade == null ? null : new ReviewApplicationDetailResponse.GradeInfo(
                        grade.getDefaultProbability(), grade.getGradeStatus(), grade.getExplanation(),
                        List.of(), 4, 8),
                order == null ? null : new ReviewApplicationDetailResponse.OrderInfo(
                        order.getId(), order.getOrderNumber(), order.getItemName(), order.getOrderAmount(),
                        order.getDeliveryDueDate(), order.getQuantity(), order.getDeliveryLocation(),
                        order.getOrderStatus()),
                chainPath.isEmpty() ? null : (chainPath.size() - 1) + "차", chainPath,
                application.getSystemResult(), application.getReviewResult(),
                decision == null ? null : new ReviewApplicationDetailResponse.DecisionInfo(
                        decision.getReason(), decision.getEmployee().getId(), decision.getCreatedAt()),
                reviewKind);
    }

    private Boolean clear(Boolean negativeFlag) {
        return negativeFlag == null ? null : !negativeFlag;
    }

    private Boolean clearEither(Boolean first, Boolean second) {
        return first == null || second == null ? null : !first && !second;
    }

    private Boolean acceptedOrder(Order order) {
        if (order == null) {
            return null;
        }
        if (order.getAcceptedAt() != null) {
            return true;
        }
        String status = order.getOrderStatus();
        return status == null ? null : status.equals("ACCEPTED") || status.equals("DELIVERED");
    }

    private List<String> chainPath(Order basisOrder) {
        List<Order> linkedOrders = new ArrayList<>();
        Set<Long> visited = new HashSet<>();
        for (Order current = basisOrder; current != null; current = current.getParentOrder() == null
                ? null : orderRepository.findById(current.getParentOrder().getId()).orElse(null)) {
            if (!visited.add(current.getId())) {
                throw new IllegalStateException("Order chain contains a cycle");
            }
            linkedOrders.add(current);
        }
        Collections.reverse(linkedOrders);
        List<String> companyChain = new ArrayList<>();
        companyChain.add(companyRepository.findById(linkedOrders.getFirst().getBuyerId())
                .orElseThrow().getCompanyName());
        for (Order order : linkedOrders) {
            companyChain.add(companyRepository.findById(order.getSupplierId())
                    .orElseThrow().getCompanyName());
        }
        return companyChain;
    }

    /** status가 있으면 그 상태만, 없으면 group 묶음, 둘 다 없으면 전체. 둘 다 오면 겹치는 상태만 */
    private static List<LimitApplicationStatus> searchStatuses(
            LimitApplicationStatus status, ReviewStatusGroup group) {
        List<LimitApplicationStatus> base = group == null
                ? List.of(LimitApplicationStatus.values()) : group.statuses();
        if (status == null) {
            return base;
        }
        return base.contains(status) ? List.of(status) : List.of();
    }

    private long count(Map<LimitApplicationStatus, Long> counts, LimitApplicationStatus status) {
        return counts.getOrDefault(status, 0L);
    }

    private record SearchRange(LocalDateTime fromAt, LocalDateTime untilAt, String companyName) {
    }
}
