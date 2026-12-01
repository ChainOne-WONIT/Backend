package wonit.chainone.backend.domain.order.service;

import java.time.temporal.ChronoUnit;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import wonit.chainone.backend.domain.company.repository.CompanyRepository;
import wonit.chainone.backend.domain.order.dto.request.OrderRegistrationRequest;
import wonit.chainone.backend.domain.order.dto.response.OrderRegistrationResponse;
import wonit.chainone.backend.domain.order.entity.Order;
import wonit.chainone.backend.domain.order.repository.OrderRepository;
import wonit.chainone.backend.global.code.GeneralErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Service
@RequiredArgsConstructor
public class OrderRegistrationService {
    private final OrderRepository orderRepository;
    private final CompanyRepository companyRepository;

    @Transactional
    public OrderRegistrationResponse register(Long buyerId, OrderRegistrationRequest request) {
        long paymentDays = ChronoUnit.DAYS.between(request.deliveryDueDate(), request.expectedPaymentDate());
        if (buyerId.equals(request.supplierId()) || paymentDays < 0 || paymentDays > 60) {
            throw new GeneralException(GeneralErrorCode.INVALID_PARAMETER);
        }

        var supplier = companyRepository.findById(request.supplierId())
                .filter(company -> company.getStatus() == CompanyStatus.APPROVED)
                .orElseThrow(() -> new GeneralException(GeneralErrorCode.USER_NOT_FOUND));
        var buyer = companyRepository.getReferenceById(buyerId);
        Order order = Order.builder()
                .orderNumber("DRAFT-" + UUID.randomUUID())
                .buyer(buyer)
                .supplier(supplier)
                .itemName(request.itemName())
                .quantity(request.quantity())
                .orderAmount(request.orderAmount())
                .deliveryDueDate(request.deliveryDueDate())
                .deliveryLocation(request.deliveryLocation())
                .expectedPaymentDate(request.expectedPaymentDate())
                .orderStatus("PENDING")
                .build();

        // IDENTITY requires an insert before the PO-{id} number can be assigned.
        orderRepository.save(order);
        order.assignGeneratedOrderNumber();
        orderRepository.flush();
        return new OrderRegistrationResponse(
                order.getId(), order.getOrderNumber(), order.getOrderStatus(), order.getCreatedAt());
    }
}
