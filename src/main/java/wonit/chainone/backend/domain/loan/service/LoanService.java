package wonit.chainone.backend.domain.loan.service;

import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.loan.dto.response.LoanDetailResponse;
import wonit.chainone.backend.domain.loan.dto.response.LoanSummaryResponse;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.exception.LoanErrorCode;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class LoanService {
    /** 대출 상세를 열 때 고를 수 있는 조회 사유 */
    private static final Set<String> VIEW_REASONS = Set.of("승인 심사", "사후관리", "고객 문의 대응");

    private final LoanRepository loanRepository;
    private final GradeRepository gradeRepository;
    private final EmployeeRepository employeeRepository;
    private final LogRepository logRepository;
    private final OrderRepository orderRepository;
    private final CompanyRepository companyRepository;

    /**
     * [L0100·L0210·L0220·L0240] 대출 목록.
     * status는 쉼표로 여러 개를 받으며, 없으면 모든 상태를 조회합니다.
     */
    public List<LoanSummaryResponse> getLoans(String status, String companyName, Long companyId) {
        Set<LoanStatus> statuses = parseStatuses(status);
        String nameFilter = isBlank(companyName) ? null : companyName.trim().toLowerCase(Locale.ROOT);
        List<Loan> loans = loanRepository.search(statuses);
        if (loans.isEmpty()) {
            return List.of();
        }
        // 발주는 trade DB, 기업은 RDS에 있으므로 각각 한 번에 읽어 맞춘다
        Map<Long, Order> orders = orderRepository.findAllById(
                        loans.stream().map(Loan::getOrderId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(Order::getId, Function.identity()));
        Set<Long> companyIds = new HashSet<>();
        orders.values().forEach(order -> {
            companyIds.add(order.getBuyerId());
            companyIds.add(order.getSupplierId());
        });
        Map<Long, Company> companies = companyRepository.findAllById(companyIds).stream()
                .collect(Collectors.toMap(Company::getId, Function.identity()));

        return loans.stream()
                .filter(loan -> orders.containsKey(loan.getOrderId()))
                .filter(loan -> {
                    Order order = orders.get(loan.getOrderId());
                    Company supplier = companies.get(order.getSupplierId());
                    return supplier != null && companies.containsKey(order.getBuyerId())
                            && (companyId == null || companyId.equals(supplier.getId()))
                            && (nameFilter == null
                                || supplier.getCompanyName().toLowerCase(Locale.ROOT).contains(nameFilter));
                })
                .map(loan -> {
                    Order order = orders.get(loan.getOrderId());
                    return LoanSummaryResponse.of(loan, order, companies.get(order.getSupplierId()),
                            companies.get(order.getBuyerId()));
                })
                .toList();
    }

    /**
     * [L0230] 대출 상세. 조회할 때마다 log에 조회 기록(VIEW_EVALUATION)을 남깁니다.
     * target_id에는 대출 id를, reason에는 조회 사유를 넣습니다.
     */
    @Transactional
    public LoanDetailResponse getLoan(Long loanId, Long employeeId, String reason) {
        String viewReason = parseViewReason(reason);
        Loan loan = loanRepository.findDetailById(loanId)
                .orElseThrow(() -> new GeneralException(LoanErrorCode.LOAN_NOT_FOUND));
        Employee employee = employeeRepository.findById(employeeId)
                .orElseThrow(() -> new GeneralException(LoanErrorCode.EMPLOYEE_NOT_FOUND));
        Order order = orderRepository.findById(loan.getOrderId())
                .orElseThrow(() -> new IllegalStateException("Loan order not found: " + loan.getOrderId()));
        Company company = companyRepository.findById(order.getSupplierId())
                .orElseThrow(() -> new IllegalStateException("Order company not found: " + order.getSupplierId()));

        logRepository.save(Log.builder()
                .actionType(LogActionType.VIEW_EVALUATION)
                .outcome(LogOutcome.SUCCESS)
                .reason(viewReason)
                .targetId(loan.getId())
                .company(company)
                .employee(employee)
                .build());

        Grade latestGrade = gradeRepository.findLatestByCompanyIds(List.of(company.getId())).stream()
                .findFirst()
                .orElse(null);
        return LoanDetailResponse.of(loan, order, company, latestGrade);
    }

    private Set<LoanStatus> parseStatuses(String status) {
        if (isBlank(status)) {
            return EnumSet.allOf(LoanStatus.class);
        }
        List<LoanStatus> statuses = new ArrayList<>();
        for (String value : status.split(",")) {
            if (value.isBlank()) {
                continue;
            }
            try {
                statuses.add(LoanStatus.valueOf(value.trim().toUpperCase(Locale.ROOT)));
            } catch (IllegalArgumentException e) {
                throw new GeneralException(LoanErrorCode.INVALID_LOAN_STATUS);
            }
        }
        return statuses.isEmpty() ? EnumSet.allOf(LoanStatus.class) : EnumSet.copyOf(statuses);
    }

    private String parseViewReason(String reason) {
        String trimmed = reason == null ? "" : reason.trim();
        if (!VIEW_REASONS.contains(trimmed)) {
            throw new GeneralException(LoanErrorCode.INVALID_VIEW_REASON);
        }
        return trimmed;
    }

    private boolean isBlank(String value) {
        return value == null || value.isBlank();
    }
}
