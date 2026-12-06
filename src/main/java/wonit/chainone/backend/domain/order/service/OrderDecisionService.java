package wonit.chainone.backend.domain.order.service;

import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.order.dto.response.OrderStatusResponse;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.exception.OrderErrorCode;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Service
@RequiredArgsConstructor
public class OrderDecisionService {
    private final OrderRepository orderRepository;

    @Transactional(transactionManager = "tradeTransactionManager")
    public OrderStatusResponse cancel(Long companyId, Long orderId) {
        Order order = findOrderForUpdate(orderId);
        if (!companyId.equals(order.getBuyerId())) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        order.cancel();
        orderRepository.flush();
        return new OrderStatusResponse(order.getId(), order.getOrderStatus());
    }

    @Transactional(transactionManager = "tradeTransactionManager")
    public OrderStatusResponse reject(Long companyId, Long orderId) {
        Order order = findOrderForUpdate(orderId);
        if (!companyId.equals(order.getSupplierId())) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        order.reject();
        orderRepository.flush();
        return new OrderStatusResponse(order.getId(), order.getOrderStatus());
    }

    private Order findOrderForUpdate(Long orderId) {
        return orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new GeneralException(OrderErrorCode.ORDER_NOT_FOUND));
    }
}
