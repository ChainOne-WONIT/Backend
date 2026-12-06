package wonit.chainone.backend.domain.order.service;

import java.time.Clock;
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
    private final Clock clock;

    @Transactional(transactionManager = "tradeTransactionManager")
    public PaymentRegistrationResponse registerPayment(Long companyId, Long orderId) {
        var order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new GeneralException(OrderErrorCode.ORDER_NOT_FOUND));
        if (!companyId.equals(order.getBuyerId())) {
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

    @Transactional(transactionManager = "tradeTransactionManager")
    public PaymentConfirmationResponse confirmPayment(Long companyId, Long orderId) {
        Order order = findPaidOrderForSupplier(companyId, orderId);
        OrderPayment payment = findPayment(order);
        if (loanRepository.existsByOrderIdAndStatusNot(orderId, LoanStatus.REPAID)) {
            throw new GeneralException(OrderErrorCode.LOAN_REPAYMENT_NOT_READY);
        }
        LocalDateTime now = LocalDateTime.now(clock);
        payment.confirmReceipt(now);
        order.completePayment(now);
        orderRepository.flush();
        return new PaymentConfirmationResponse(orderId, order.getOrderStatus(), payment.getReceiptStatus(),
                payment.getReceivedAt(), null);
    }

    @Transactional(transactionManager = "tradeTransactionManager")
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
        if (!companyId.equals(order.getSupplierId())) {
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
