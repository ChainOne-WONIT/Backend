package wonit.chainone.backend.domain.loan.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.entity.LoanRepayment;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.repository.LoanRepaymentRepository;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.order.dto.response.PaymentConfirmationResponse.RepaidLoan;
import wonit.chainone.backend.domain.order.entity.OrderPayment;

/**
 * 발주 대금이 입금되면 그 대금으로 발주의 생산자금(실행·연체)을 갚는다.
 * 대출·한도는 RDS에, 발주 대금은 거래 DB에 있어 입금 확인(거래 DB 트랜잭션)과 따로 RDS 트랜잭션으로 처리한다.
 */
@Service
@RequiredArgsConstructor
public class LoanAutoRepaymentService {
    private final LoanRepository loanRepository;
    private final LoanRepaymentRepository loanRepaymentRepository;

    /** 갚은 대출 (없으면 null). 상환 기록을 남기고 그만큼 기업 한도 사용액을 되돌린다 */
    @Transactional
    public RepaidLoan repay(OrderPayment payment, LocalDateTime now) {
        RepaidLoan result = null;
        for (Loan loan : loanRepository.findByOrderIdAndStatusIn(payment.getOrder().getId(),
                EnumSet.of(LoanStatus.EXECUTED, LoanStatus.OVERDUE))) {
            BigDecimal principal = loan.getLoanAmount();
            loan.repay();
            var limit = loan.getCreditLimit();
            BigDecimal release = principal.min(limit.getUsedAmount());
            if (release.signum() > 0) {
                limit.release(release);
            }
            loanRepaymentRepository.save(LoanRepayment.builder()
                    .loan(loan)
                    .orderPayment(payment)
                    .principalAmount(principal)
                    .interestAmount(interest(loan, now))
                    .repaidAt(now)
                    .build());
            result = new RepaidLoan(loan.getId(), loan.getStatus().name(), principal);
        }
        return result;
    }

    /** 실행일부터 상환일까지 연이율로 계산한 이자 (이율이 없으면 0) */
    static BigDecimal interest(Loan loan, LocalDateTime now) {
        if (loan.getLoanInterestRate() == null || loan.getLoanExecutionDate() == null) {
            return BigDecimal.ZERO;
        }
        long days = Math.max(0, ChronoUnit.DAYS.between(loan.getLoanExecutionDate(), now.toLocalDate()));
        return loan.getLoanAmount().multiply(loan.getLoanInterestRate())
                .multiply(BigDecimal.valueOf(days))
                .divide(BigDecimal.valueOf(365), 2, RoundingMode.HALF_UP);
    }
}
