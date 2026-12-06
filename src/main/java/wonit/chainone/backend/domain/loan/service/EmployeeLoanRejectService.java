package wonit.chainone.backend.domain.loan.service;

import lombok.RequiredArgsConstructor;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.employee.entity.Employee;
import wonit.chainone.backend.domain.employee.service.EmployeeResolver;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.loan.dto.response.LoanRejectResponse;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.exception.LoanRejectErrorCode;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.domain.log.entity.Log;
import wonit.chainone.backend.domain.log.enums.LogActionType;
import wonit.chainone.backend.domain.log.enums.LogOutcome;
import wonit.chainone.backend.domain.log.repository.LogRepository;
import wonit.chainone.backend.global.exception.GeneralException;

/**
 * 대출 거절. 한도 사용액(used_amount)은 승인(실행)할 때 더하므로, 심사 대기 중인 대출을 거절할 때는
 * 한도에서 뺄 금액이 없다.
 */
@Service
@RequiredArgsConstructor
public class EmployeeLoanRejectService {
    private final LoanRepository loanRepository;
    private final LogRepository logRepository;
    private final EmployeeResolver employeeResolver;
    private final OrderRepository orderRepository;
    private final CompanyRepository companyRepository;

    @Transactional
    public LoanRejectResponse reject(Long loanId, String reviewReason, Jwt jwt) {
        Employee employee = employeeResolver.require(jwt);
        Loan loan = loanRepository.findForReview(loanId)
                .orElseThrow(() -> new GeneralException(LoanRejectErrorCode.LOAN_NOT_FOUND));
        if (loan.getReviewStatus() != LoanReviewStatus.PENDING) {
            throw new GeneralException(LoanRejectErrorCode.LOAN_NOT_UNDER_REVIEW);
        }
        String reason = reviewReason.trim();
        loan.reject(employee, reason);
        logRepository.save(Log.builder()
                .actionType(LogActionType.REJECT)
                .outcome(LogOutcome.SUCCESS)
                .reason(reason)
                .targetId(loan.getId())
                .company(companyRepository.findById(orderRepository.findById(loan.getOrderId())
                        .orElseThrow().getSupplierId()).orElseThrow())
                .employee(employee)
                .build());
        return new LoanRejectResponse(loan.getId(), loan.getReviewStatus(), loan.getReviewReason());
    }
}
