package wonit.chainone.backend.domain.order.scheduler;

import java.time.Clock;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import wonit.chainone.backend.domain.order.repository.DeliveryRepository;
import wonit.chainone.backend.domain.order.service.OrderDeliveryService;

@Slf4j
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "orders.receipt-auto-confirm-enabled", havingValue = "true", matchIfMissing = true)
public class ReceiptAutoConfirmationScheduler {
    private final DeliveryRepository deliveryRepository;
    private final OrderDeliveryService orderDeliveryService;
    private final Clock clock;

    @Scheduled(fixedDelayString = "${orders.receipt-auto-confirm-delay-ms:60000}")
    public void confirmOverdueReceipts() {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(10);
        long afterOrderId = 0;
        var page = PageRequest.of(0, 100);
        var orderIds = deliveryRepository.findUnconfirmedOrderIds(cutoff, afterOrderId, page);
        while (!orderIds.isEmpty()) {
            for (Long orderId : orderIds) {
                try {
                    orderDeliveryService.autoConfirmReceipt(orderId);
                } catch (RuntimeException exception) {
                    log.error("Automatic receipt confirmation failed for order {}", orderId, exception);
                }
            }
            afterOrderId = orderIds.getLast();
            orderIds = deliveryRepository.findUnconfirmedOrderIds(cutoff, afterOrderId, page);
        }
    }
}
