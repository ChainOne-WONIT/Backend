package wonit.chainone.backend.domain.order.service;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.order.dto.response.DeliveryRegistrationResponse;
import wonit.chainone.backend.domain.order.dto.response.ReceiptConfirmationResponse;
import wonit.chainone.backend.domain.order.entity.Delivery;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.exception.OrderErrorCode;
import wonit.chainone.backend.domain.order.repository.DeliveryRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Service
@RequiredArgsConstructor
public class OrderDeliveryService {
    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;
    private final Clock clock;

    @Transactional(transactionManager = "tradeTransactionManager")
    public DeliveryRegistrationResponse registerDelivery(Long companyId, Long orderId) {
        Order order = findOrderForUpdate(orderId);
        requireCompany(companyId, order.getSupplierId());
        order.markDelivered();
        LocalDateTime now = LocalDateTime.now(clock);
        var today = now.toLocalDate();
        Delivery delivery = Delivery.builder()
                .order(order)
                .deliveryDate(today)
                .registeredAt(now)
                .delayed(order.getDeliveryDueDate() != null && today.isAfter(order.getDeliveryDueDate()))
                .autoConfirmed(false)
                .paymentDeadline(today.plusDays(60))
                .autoConfirmed(false)
                .build();
        deliveryRepository.saveAndFlush(delivery);
        return new DeliveryRegistrationResponse(orderId, order.getOrderStatus(), delivery.getId(),
                delivery.getDeliveryDate(), delivery.getDelayed(), delivery.getPaymentDeadline());
    }

    @Transactional(transactionManager = "tradeTransactionManager")
    public ReceiptConfirmationResponse confirmReceipt(Long companyId, Long orderId) {
        Order order = findOrderForUpdate(orderId);
        requireCompany(companyId, order.getBuyerId());
        if (!"DELIVERED".equals(order.getOrderStatus())) {
            throw new GeneralException(OrderErrorCode.ORDER_STATUS_CONFLICT);
        }
        Delivery delivery = findDelivery(orderId);
        return confirm(order, delivery, LocalDateTime.now(clock), false);
    }

    @Transactional(transactionManager = "tradeTransactionManager")
    public boolean autoConfirmReceipt(Long orderId) {
        Order order = findOrderForUpdate(orderId);
        if (!"DELIVERED".equals(order.getOrderStatus())) {
            return false;
        }
        Delivery delivery = findDelivery(orderId);
        LocalDateTime now = LocalDateTime.now(clock);
        if (delivery.getReceiptConfirmedAt() != null || delivery.getRegisteredAt() == null
                || delivery.getRegisteredAt().isAfter(now.minusDays(10))) {
            return false;
        }
        confirm(order, delivery, now, true);
        return true;
    }

    private ReceiptConfirmationResponse confirm(Order order, Delivery delivery, LocalDateTime now, boolean automatic) {
        delivery.confirmReceipt(now, automatic);
        order.confirmReceipt();
        orderRepository.flush();
        return new ReceiptConfirmationResponse(order.getId(), order.getOrderStatus(),
                delivery.getReceiptConfirmedAt(), delivery.getAutoConfirmed());
    }

    private Order findOrderForUpdate(Long orderId) {
        return orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new GeneralException(OrderErrorCode.ORDER_NOT_FOUND));
    }

    private Delivery findDelivery(Long orderId) {
        return deliveryRepository.findFirstByOrderIdOrderByIdDesc(orderId)
                .orElseThrow(() -> new GeneralException(OrderErrorCode.DELIVERY_STATE_CONFLICT));
    }

    private void requireCompany(Long companyId, Long participantId) {
        if (!companyId.equals(participantId)) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
    }
}
