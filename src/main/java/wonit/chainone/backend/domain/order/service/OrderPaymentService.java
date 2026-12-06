package wonit.chainone.backend.domain.order.service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.EnumSet;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.order.dto.response.PaymentRegistrationResponse;
import wonit.chainone.backend.domain.order.dto.response.PaymentConfirmationResponse;
import wonit.chainone.backend.domain.order.dto.response.PaymentNotReceivedResponse;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.loan.repository.LoanRepository;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.entity.LoanRepayment;
import wonit.chainone.backend.domain.loan.repository.LoanRepaymentRepository;
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;
import wonit.chainone.backend.domain.order.exception.OrderErrorCode;
import wonit.chainone.backend.domain.order.repository.OrderPaymentRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Service
@RequiredArgsConstructor
public class OrderPaymentService {
    private final OrderRepository orderRepository;
    private final OrderPaymentRepository orderPaymentRepository;
    private final LoanRepository loanRepository;
    private final LoanRepaymentRepository loanRepaymentRepository;
    private final Clock clock;

    @Transactional
    public PaymentRegistrationResponse registerPayment(Long companyId, Long orderId) {
        var order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new GeneralException(OrderErrorCode.ORDER_NOT_FOUND));
        if (!companyId.equals(order.getBuyer().getId())) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        order.markPaid();
        LocalDateTime now = LocalDateTime.now(clock);
        var payment = OrderPayment.builder()
                .order(order)
                .paymentDate(now.toLocalDate())
                .paymentAmount(order.getOrderAmount())
                .registeredAt(now)
                .receiptStatus(ReceiptStatus.PENDING)
                .build();
        orderPaymentRepository.saveAndFlush(payment);
        return new PaymentRegistrationResponse(orderId, order.getOrderStatus(), payment.getId(),
                payment.getPaymentDate(), payment.getPaymentAmount(), payment.getReceiptStatus());
    }

    @Transactional
    public PaymentConfirmationResponse confirmPayment(Long companyId, Long orderId) {
        Order order = findPaidOrderForSupplier(companyId, orderId);
        OrderPayment payment = findPayment(order);
        LocalDateTime now = LocalDateTime.now(clock);
        payment.confirmReceipt(now);
        order.completePayment(now);
        PaymentConfirmationResponse.RepaidLoan repaid = repayLoans(orderId, payment, now);
        orderRepository.flush();
        return new PaymentConfirmationResponse(orderId, order.getOrderStatus(), payment.getReceiptStatus(),
                payment.getReceivedAt(), repaid);
    }

    /**
     * 입금된 대금으로 이 발주의 생산자금(실행·연체)을 자동 상환한다.
     * 상환 기록을 남기고, 그만큼 기업 한도 사용액을 되돌린다.
     */
    private PaymentConfirmationResponse.RepaidLoan repayLoans(Long orderId, OrderPayment payment, LocalDateTime now) {
        PaymentConfirmationResponse.RepaidLoan result = null;
        for (Loan loan : loanRepository.findByOrderIdAndStatusIn(orderId,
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
            result = new PaymentConfirmationResponse.RepaidLoan(loan.getId(), loan.getStatus().name(), principal);
        }
        return result;
    }

    /** 실행일부터 상환일까지 연이율로 계산한 이자 (이율이 없으면 0) */
    private static BigDecimal interest(Loan loan, LocalDateTime now) {
        if (loan.getLoanInterestRate() == null || loan.getLoanExecutionDate() == null) {
            return BigDecimal.ZERO;
        }
        long days = Math.max(0, ChronoUnit.DAYS.between(loan.getLoanExecutionDate(), now.toLocalDate()));
        return loan.getLoanAmount().multiply(loan.getLoanInterestRate())
                .multiply(BigDecimal.valueOf(days))
                .divide(BigDecimal.valueOf(365), 2, RoundingMode.HALF_UP);
    }

    @Transactional
    public PaymentNotReceivedResponse reportNotReceived(Long companyId, Long orderId) {
        Order order = findPaidOrderForSupplier(companyId, orderId);
        OrderPayment payment = findPayment(order);
        payment.reportNotReceived();
        orderPaymentRepository.flush();
        return new PaymentNotReceivedResponse(orderId, order.getOrderStatus(), payment.getReceiptStatus());
    }

    private Order findPaidOrderForSupplier(Long companyId, Long orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new GeneralException(OrderErrorCode.ORDER_NOT_FOUND));
        if (!companyId.equals(order.getSupplier().getId())) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        if (!"PAID".equals(order.getOrderStatus())) {
            throw new GeneralException(OrderErrorCode.ORDER_STATUS_CONFLICT);
        }
        return order;
    }

    private OrderPayment findPayment(Order order) {
        OrderPayment payment = orderPaymentRepository.findFirstByOrderIdOrderByIdDesc(order.getId())
                .orElseThrow(() -> new GeneralException(OrderErrorCode.PAYMENT_STATE_CONFLICT));
        if (payment.getPaymentAmount().compareTo(order.getOrderAmount()) != 0) {
            throw new GeneralException(OrderErrorCode.PAYMENT_STATE_CONFLICT);
        }
        return payment;
    }
}
