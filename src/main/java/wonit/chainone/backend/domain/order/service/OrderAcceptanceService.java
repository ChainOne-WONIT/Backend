package wonit.chainone.backend.domain.order.service;

import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.order.dto.response.OrderAcceptanceResponse;
import wonit.chainone.backend.domain.order.exception.OrderErrorCode;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.global.security.exception.AuthErrorCode;

@Service
@RequiredArgsConstructor
public class OrderAcceptanceService {
    private final OrderRepository orderRepository;

    @Transactional(transactionManager = "tradeTransactionManager")
    public OrderAcceptanceResponse accept(Long companyId, Long orderId) {
        var order = orderRepository.findByIdForUpdate(orderId)
                .orElseThrow(() -> new GeneralException(OrderErrorCode.ORDER_NOT_FOUND));
        if (!companyId.equals(order.getSupplierId())) {
            throw new GeneralException(AuthErrorCode.ACCESS_DENIED);
        }
        order.accept(LocalDateTime.now());
        orderRepository.flush();
        return new OrderAcceptanceResponse(order.getId(), order.getOrderStatus(), order.getAcceptedAt());
    }
}
