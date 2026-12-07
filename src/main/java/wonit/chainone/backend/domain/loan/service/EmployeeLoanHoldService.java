package wonit.chainone.backend.domain.loan.service;

import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.credit.entity.Grade;
import wonit.chainone.backend.domain.credit.repository.GradeRepository;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.loan.dto.response.LoanDetailResponse;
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

/**
 * [L0230] 대출 보류. 승인 대기(REQUESTED) 중인 신청을 사유와 함께 HOLD로 바꾸고 처리 기록(HOLD_LOAN)을 남긴다.
 * 보류한 대출도 나중에 승인(POST /api/v1/employees/loans/{id}/approve)할 수 있다.
 */
@Service
@RequiredArgsConstructor
public class EmployeeLoanHoldService {
    private final LoanRepository loanRepository;
    private final GradeRepository gradeRepository;
    private final LogRepository logRepository;
    private final EmployeeResolver employeeResolver;
    private final OrderRepository orderRepository;
    private final CompanyRepository companyRepository;

    @Transactional
    public LoanDetailResponse hold(Long loanId, String reason, Jwt jwt) {
        Employee employee = employeeResolver.require(jwt);
        Loan loan = loanRepository.findForReview(loanId)
                .orElseThrow(() -> new GeneralException(LoanErrorCode.LOAN_NOT_FOUND));
        if (loan.getStatus() != LoanStatus.REQUESTED) {
            throw new GeneralException(LoanErrorCode.LOAN_NOT_REQUESTED);
        }
        String trimmed = reason.trim();
        Order order = orderRepository.findById(loan.getOrderId())
                .orElseThrow(() -> new GeneralException(LoanErrorCode.LOAN_NOT_FOUND));
        Company supplier = companyRepository.findById(order.getSupplierId())
                .orElseThrow(() -> new GeneralException(LoanErrorCode.LOAN_NOT_FOUND));
        loan.hold(employee, trimmed);
        logRepository.save(Log.builder()
                .actionType(LogActionType.HOLD_LOAN)
                .outcome(LogOutcome.SUCCESS)
                .reason(trimmed)
                .targetId(loan.getId())
                .company(supplier)
                .employee(employee)
                .build());
        Loan detail = loanRepository.findDetailById(loanId).orElse(loan);
        Grade grade = gradeRepository.findLatestByCompanyIds(List.of(supplier.getId()))
                .stream().findFirst().orElse(null);
        return LoanDetailResponse.of(detail, order, supplier, grade);
    }
}
