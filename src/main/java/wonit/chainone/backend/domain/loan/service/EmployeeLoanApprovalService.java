package wonit.chainone.backend.domain.loan.service;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.exception.ReviewErrorCode;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.repository.EmployeeRepository;
import wonit.chainone.backend.domain.loan.dto.response.LoanApprovalResponse;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.repository.EmployeeLoanQueryRepository;
import wonit.chainone.backend.domain.loan.exception.LoanApprovalErrorCode;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
public class EmployeeLoanApprovalService {
    // 만기일 = 근거 발주 납기일 + 60일
    private static final long MATURITY_DAYS_AFTER_DELIVERY = 60;

    private final LoanRepository loanRepository;
    private final LogRepository logRepository;
    private final EmployeeRepository employeeRepository;
    private final OrderRepository orderRepository;
    private final CompanyRepository companyRepository;
    private final EmployeeLoanQueryRepository loanQueryRepository;

    @Transactional
    public LoanApprovalResponse approve(Long loanId, Jwt jwt) {
        Employee employee = requireEmployee(jwt);
        Loan loan = loanRepository.findForApproval(loanId)
                .orElseThrow(() -> new GeneralException(LoanApprovalErrorCode.LOAN_NOT_FOUND));
        if (!loan.isAwaitingApproval()) {
            throw new GeneralException(LoanApprovalErrorCode.LOAN_NOT_PENDING);
        }

        LocalDate today = LocalDate.now();
        CreditLimit creditLimit = loan.getCreditLimit();
        if (today.isBefore(creditLimit.getStartDate()) || today.isAfter(creditLimit.getEndDate())) {
            throw new GeneralException(LoanApprovalErrorCode.CREDIT_LIMIT_EXPIRED);
        }
        // 한도는 기업 하나에 하나: 잔액 = 승인 한도 − 그 기업의 실행 중(실행·연체) 대출 합계
        Long supplierId = creditLimit.getLimitApplication().getSupplierCompany().getId();
        BigDecimal outstanding = loanQueryRepository.sumOutstandingByCompanies(List.of(supplierId)).stream()
                .findFirst().map(row -> (BigDecimal) row[1]).orElse(BigDecimal.ZERO);
        BigDecimal remaining = creditLimit.getApprovedAmount()
                .subtract(outstanding.max(creditLimit.getUsedAmount()));
        if (loan.getLoanAmount().compareTo(remaining) > 0) {
            throw new GeneralException(LoanApprovalErrorCode.CREDIT_LIMIT_INSUFFICIENT);
        }
        var order = orderRepository.findById(loan.getOrderId())
                .orElseThrow(() -> new IllegalStateException("Loan order not found"));
        LocalDate dueDate = order.getDeliveryDueDate();
        if (dueDate == null) {
            throw new GeneralException(LoanApprovalErrorCode.DELIVERY_DUE_DATE_MISSING);
        }

        creditLimit.reserve(loan.getLoanAmount());
        loan.approveAndExecute(employee, today, dueDate.plusDays(MATURITY_DAYS_AFTER_DELIVERY));
        logRepository.save(Log.builder()
                .actionType(LogActionType.APPROVE)
                .outcome(LogOutcome.SUCCESS)
                .targetId(loan.getId())
                .company(companyRepository.findById(order.getSupplierId()).orElseThrow())
                .employee(employee)
                .build());
        return new LoanApprovalResponse(loan.getId(), loan.getStatus(), loan.getReviewStatus(),
                loan.getLoanExecutionDate(), loan.getLoanExpirationDate(), employee.getName());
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
