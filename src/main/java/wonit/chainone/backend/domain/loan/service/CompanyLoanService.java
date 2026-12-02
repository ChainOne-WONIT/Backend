package wonit.chainone.backend.domain.loan.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.credit.entity.CreditLimit;
import wonit.chainone.backend.domain.credit.repository.CreditLimitRepository;
import wonit.chainone.backend.domain.loan.dto.response.CompanyLoanResponse;
import wonit.chainone.backend.domain.loan.dto.response.LoanApplyResponse;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.exception.CompanyLoanErrorCode;
import wonit.chainone.backend.domain.loan.repository.LoanRepaymentRepository;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderFundRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Service
@Transactional(readOnly = true)
@RequiredArgsConstructor
public class CompanyLoanService {
    // 생산자금은 발주금액의 80%까지
    private static final BigDecimal LOAN_RATIO = new BigDecimal("0.8");

    private final OrderFundRepository orderRepository;
    private final CreditLimitRepository creditLimitRepository;
    private final LoanRepository loanRepository;
    private final LoanRepaymentRepository repaymentRepository;

    @Transactional
    public LoanApplyResponse apply(Long companyId, Long orderId) {
        Order order = orderRepository.findWithPartiesById(orderId)
                .orElseThrow(() -> new GeneralException(CompanyLoanErrorCode.ORDER_NOT_FOUND));
        if (!companyId.equals(order.getSupplier().getId())) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        if (order.getAcceptedAt() == null) {
            throw new GeneralException(CompanyLoanErrorCode.ORDER_NOT_ACCEPTED);
        }
        if (order.getFullyPaidAt() != null) {
            throw new GeneralException(CompanyLoanErrorCode.ORDER_ALREADY_PAID);
        }

        // 한도를 잠근 뒤에 중복 신청과 잔액을 본다. 같은 발주처 한도로 들어오는 신청은 여기서 줄을 선다
        CreditLimit creditLimit = creditLimitRepository.findLatestForUpdate(
                        companyId, order.getBuyer().getId(), PageRequest.of(0, 1)).stream()
                .findFirst()
                .orElseThrow(() -> new GeneralException(CompanyLoanErrorCode.CREDIT_LIMIT_NOT_FOUND));
        if (loanRepository.existsActiveByOrderId(orderId)) {
            throw new GeneralException(CompanyLoanErrorCode.LOAN_ALREADY_EXISTS);
        }
        LocalDate today = LocalDate.now();
        if (today.isBefore(creditLimit.getStartDate()) || today.isAfter(creditLimit.getEndDate())) {
            throw new GeneralException(CompanyLoanErrorCode.CREDIT_LIMIT_EXPIRED);
        }

        BigDecimal available = creditLimit.getApprovedAmount()
                .subtract(creditLimit.getUsedAmount())
                .subtract(loanRepository.sumPendingAmountByCreditLimit(creditLimit.getId()));
        BigDecimal requested = order.getOrderAmount().multiply(LOAN_RATIO).setScale(0, RoundingMode.DOWN);
        BigDecimal loanAmount = requested.min(available);
        if (loanAmount.signum() <= 0) {
            throw new GeneralException(CompanyLoanErrorCode.CREDIT_LIMIT_INSUFFICIENT);
        }

        Loan loan = loanRepository.saveAndFlush(Loan.builder()
                .loanAmount(loanAmount)
                .order(order)
                .creditLimit(creditLimit)
                .status(LoanStatus.REQUESTED)
                .reviewStatus(LoanReviewStatus.PENDING)
                .build());
        return new LoanApplyResponse(loan.getId(), order.getId(), loan.getLoanAmount(), loan.getStatus(),
                loan.getCreatedAt());
    }

    public List<CompanyLoanResponse> myLoans(Long companyId) {
        List<Loan> loans = loanRepository.findCompanyLoans(companyId);
        List<Long> repaidIds = loans.stream()
                .filter(loan -> loan.getStatus() == LoanStatus.REPAID)
                .map(Loan::getId)
                .toList();
        Map<Long, LocalDateTime> repaidAt = new HashMap<>();
        if (!repaidIds.isEmpty()) {
            for (Object[] row : repaymentRepository.findLastRepaidAt(repaidIds)) {
                repaidAt.put((Long) row[0], (LocalDateTime) row[1]);
            }
        }
        return loans.stream()
                .map(loan -> new CompanyLoanResponse(
                        loan.getId(), loan.getOrder().getId(), loan.getOrder().getOrderNumber(),
                        loan.getOrder().getItemName(), loan.getLoanAmount(), loan.getStatus(), loan.getCreatedAt(),
                        loan.getLoanExecutionDate(), loan.getLoanExpirationDate(), repaidAt.get(loan.getId())))
                .toList();
    }
}
