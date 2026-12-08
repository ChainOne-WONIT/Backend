package wonit.chainone.backend.domain.summary.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.enums.AlertStage;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.AlertRepository;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.credit.repository.LimitApplicationRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.summary.dto.response.LoanSummaryResponse;
import wonit.chainone.backend.domain.summary.dto.response.OperationSummaryResponse;
import wonit.chainone.backend.domain.summary.dto.response.ReviewSummaryResponse;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@Transactional(readOnly = true)
public class EmployeeSummaryService {
    // 심사 대기: 은행 심사 전·심사 중·신보 결과 대기
    private static final List<LimitApplicationStatus> REVIEW_PENDING_STATUSES = List.of(
            LimitApplicationStatus.SUBMITTED,
            LimitApplicationStatus.REVIEWING,
            LimitApplicationStatus.PENDING_GUARANTEE);

    // 여신 대시보드 "위험" 기준 경보 점수(주의 40 · 위험 70). 설정값 API가 생기면 그쪽에서 받는다
    private static final BigDecimal DANGER_MIN_SCORE = AlertStage.DANGER.getMinimumScore();

    private final LimitApplicationRepository applicationRepository;
    private final LoanRepository loanRepository;
    private final AlertRepository alertRepository;
    private final CompanyRepository companyRepository;
    private final CreditLimitRepository creditLimitRepository;
    private final LogRepository logRepository;
    private final EmployeeRepository employeeRepository;
    private final BigDecimal guaranteeSupplyTotal;

    public EmployeeSummaryService(
            LimitApplicationRepository applicationRepository,
            LoanRepository loanRepository,
            AlertRepository alertRepository,
            CompanyRepository companyRepository,
            CreditLimitRepository creditLimitRepository,
            LogRepository logRepository,
            EmployeeRepository employeeRepository,
            @Value("${GUARANTEE_SUPPLY_TOTAL:}") String guaranteeSupplyTotal
    ) {
        this.applicationRepository = applicationRepository;
        this.loanRepository = loanRepository;
        this.alertRepository = alertRepository;
        this.companyRepository = companyRepository;
        this.creditLimitRepository = creditLimitRepository;
        this.logRepository = logRepository;
        this.employeeRepository = employeeRepository;
        this.guaranteeSupplyTotal = guaranteeSupplyTotal == null || guaranteeSupplyTotal.isBlank()
                ? null : new BigDecimal(guaranteeSupplyTotal.trim());
    }

    public ReviewSummaryResponse review(Jwt jwt) {
        Employee employee = requireEmployee(jwt);
        LocalDateTime now = LocalDateTime.now();
        LocalDate today = now.toLocalDate();
        Common common = common(now);
        return new ReviewSummaryResponse(today,
                new ReviewSummaryResponse.Counts(
                        common.signupPending(), common.reviewPending(), common.loanPending(),
                        common.alertCompanies(),
                        applicationRepository.countByStatus(LimitApplicationStatus.PENDING_GUARANTEE),
                        logRepository.countTodayProcessed(employee.getId(), today.atStartOfDay(),
                                today.plusDays(1).atStartOfDay())),
                new ReviewSummaryResponse.Product(guaranteeSupplyTotal, common.approvedLimitSum()));
    }

    public LoanSummaryResponse loan(Jwt jwt) {
        requireEmployee(jwt);
        LocalDateTime now = LocalDateTime.now();
        Common common = common(now);
        return new LoanSummaryResponse(now.toLocalDate(),
                new LoanSummaryResponse.Counts(
                        common.signupPending(), common.reviewPending(), common.loanPending(),
                        common.alertCompanies(),
                        alertRepository.countActiveCompaniesWithScoreAtLeast(now, DANGER_MIN_SCORE)),
                new LoanSummaryResponse.Product(guaranteeSupplyTotal, common.approvedLimitSum(),
                        loanRepository.sumOutstandingLoanAmount()));
    }

    public OperationSummaryResponse operation(Jwt jwt) {
        requireEmployee(jwt);
        LocalDateTime now = LocalDateTime.now();
        Common common = common(now);
        BigDecimal remaining = guaranteeSupplyTotal == null
                ? null : guaranteeSupplyTotal.subtract(common.approvedLimitSum());
        return new OperationSummaryResponse(now.toLocalDate(),
                new OperationSummaryResponse.Counts(
                        common.signupPending(), common.reviewPending(), common.loanPending(),
                        common.alertCompanies()),
                new OperationSummaryResponse.Product(guaranteeSupplyTotal, common.approvedLimitSum(),
                        loanRepository.sumOutstandingLoanAmount(), remaining));
    }

    // 세 대시보드가 같이 쓰는 항목
    private Common common(LocalDateTime now) {
        return new Common(
                companyRepository.countByStatus(CompanyStatus.PENDING),
                applicationRepository.countByStatusIn(REVIEW_PENDING_STATUSES),
                loanRepository.countByStatus(LoanStatus.REQUESTED),
                alertRepository.countActiveCompanies(now),
                creditLimitRepository.sumActiveApprovedAmount(now.toLocalDate()));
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

    private record Common(
            long signupPending,
            long reviewPending,
            long loanPending,
            long alertCompanies,
            BigDecimal approvedLimitSum
    ) {
    }
}
