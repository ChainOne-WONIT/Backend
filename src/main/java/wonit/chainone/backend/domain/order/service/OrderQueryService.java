package wonit.chainone.backend.domain.order.service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.order.dto.response.OrderDetailResponse;
import wonit.chainone.backend.domain.order.dto.response.OrderDetailResponse.HistoryEntry;
import wonit.chainone.backend.domain.order.dto.response.OrderSummaryResponse;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.order.entity.Delivery;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.domain.order.exception.OrderErrorCode;
import wonit.chainone.backend.domain.order.repository.DeliveryRepository;
import wonit.chainone.backend.domain.order.repository.OrderPaymentRepository;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true, transactionManager = "tradeTransactionManager")
public class OrderQueryService {
    private static final Sort NEWEST_FIRST = Sort.by(Sort.Direction.DESC, "createdAt", "id");
    private final OrderRepository orderRepository;
    private final DeliveryRepository deliveryRepository;
    private final OrderPaymentRepository orderPaymentRepository;
    private final CompanyRepository companyRepository;

    public List<OrderSummaryResponse> findOrders(Long companyId, String direction, boolean todo, int page, int size) {
        if (direction != null && !direction.equals("received") && !direction.equals("sent")) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        if (page < 0 || size < 1 || size > 100 || (long) page * size > Integer.MAX_VALUE) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }

        return orderRepository.findCompanyOrders(companyId, !"received".equals(direction), !"sent".equals(direction),
                        todo, PageRequest.of(page, size, NEWEST_FIRST))
                .stream()
                .map(order -> summarize(order, companyId))
                .toList();
    }

    public OrderDetailResponse findOrder(Long companyId, Long orderId) {
        if (orderId <= 0) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }
        Order order = orderRepository.findByIdAndParticipantId(orderId, companyId)
                .orElseThrow(() -> new GeneralException(OrderErrorCode.ORDER_NOT_FOUND));
        OrderSummaryResponse summary = summarize(order, companyId);
        Delivery delivery = deliveryRepository.findFirstByOrderIdOrderByIdDesc(orderId).orElse(null);
        OrderPayment payment = orderPaymentRepository.findFirstByOrderIdOrderByIdDesc(orderId).orElse(null);
        String buyer = companyName(order.getBuyerId());
        String supplier = companyName(order.getSupplierId());
        LocalDateTime deliveredAt = delivery == null ? null : delivery.getRegisteredAt();
        LocalDateTime receivedAt = delivery == null ? null : delivery.getReceiptConfirmedAt();
        LocalDateTime paidAt = payment == null ? null : payment.getRegisteredAt();

        List<HistoryEntry> history = new ArrayList<>();
        addHistory(history, order.getCreatedAt(), "발주 등록", buyer);
        addHistory(history, order.getAcceptedAt(), "발주 수락", supplier);
        addHistory(history, deliveredAt, "납품 등록", supplier);
        addHistory(history, receivedAt, "수령 확인", receiptActor(buyer, delivery));
        addHistory(history, paidAt, "대금 지급 등록", buyer);
        addHistory(history, payment == null ? null : payment.getReceivedAt(), "입금 확인", supplier);
        history.sort(Comparator.comparing(HistoryEntry::date));

        return new OrderDetailResponse(summary.id(), summary.orderNumber(), summary.item(), summary.direction(),
                summary.counterpartyName(), summary.amount(), summary.dueDate(), summary.status(), summary.todo(),
                buyer, supplier, order.getQuantity(), order.getDeliveryLocation(), order.getExpectedPaymentDate(),
                delivery == null ? null : delivery.getDeliveryDate(), deliveredAt, receivedAt, paidAt,
                order.getFullyPaidAt(), List.copyOf(history),
                payment == null || payment.getReceiptStatus() == null ? null : payment.getReceiptStatus().name());
    }

    private OrderSummaryResponse summarize(Order order, Long companyId) {
        boolean sent = companyId.equals(order.getBuyerId());
        String status = order.getOrderStatus();
        String counterparty = companyName(sent ? order.getSupplierId() : order.getBuyerId());
        return new OrderSummaryResponse(order.getId(), order.getOrderNumber(), order.getItemName(),
                sent ? "sent" : "received", counterparty, order.getOrderAmount(), order.getDeliveryDueDate(), status,
                todoFor(sent, status));
    }

    private String companyName(Long id) {
        return companyRepository.findById(id).map(Company::getCompanyName)
                .orElseThrow(() -> new GeneralException(GeneralErrorCode.USER_NOT_FOUND));
    }

    private String todoFor(boolean sent, String status) {
        if (!sent) {
            return "PENDING".equals(status) ? "수락" : null;
        }
        return switch (status) {
            case "DELIVERED" -> "수령 확인";
            case "RECEIVED" -> "대금 지급 등록";
            case null, default -> null;
        };
    }

    private void addHistory(List<HistoryEntry> history, LocalDateTime date, String action, String actor) {
        if (date != null) {
            history.add(new HistoryEntry(date, action, actor));
        }
    }

    private String receiptActor(String buyer, Delivery delivery) {
        return delivery != null && Boolean.TRUE.equals(delivery.getAutoConfirmed()) ? "시스템" : buyer;
    }
}
