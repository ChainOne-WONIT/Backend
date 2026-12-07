package wonit.chainone.backend.domain.order.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.global.common.BaseEntity;
import wonit.chainone.backend.domain.order.exception.OrderErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Getter
@Entity
@Table(name = "orders", uniqueConstraints = @UniqueConstraint(columnNames = "order_number"))
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Order extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "order_id")
    private Long id;

    @Column(name = "order_number", nullable = false)
    private String orderNumber;

    @Column(name = "buyer_id", nullable = false)
    private Long buyerId;

    @Column(name = "item_name", nullable = false)
    private String itemName;

    @Column(name = "quantity", precision = 19, scale = 2)
    private BigDecimal quantity;

    @Column(name = "order_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal orderAmount;

    @Column(name = "delivery_due_date")
    private LocalDate deliveryDueDate;

    @Column(name = "delivery_location")
    private String deliveryLocation;

    @Column(name = "expected_payment_date")
    private LocalDate expectedPaymentDate;

    @Column(name = "order_status")
    private String orderStatus;

    @Column(name = "accepted_at")
    private LocalDateTime acceptedAt;

    @Column(name = "fully_paid_at")
    private LocalDateTime fullyPaidAt;

    @Column(name = "supplier_id", nullable = false)
    private Long supplierId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "parent_order_id")
    private Order parentOrder;

    public void assignGeneratedOrderNumber() {
        orderNumber = "PO-" + java.util.Objects.requireNonNull(id);
    }

    public void accept(LocalDateTime acceptedAt) {
        requirePending();
        this.acceptedAt = java.util.Objects.requireNonNull(acceptedAt);
        this.orderStatus = "ACCEPTED";
    }

    public void cancel() {
        requirePending();
        orderStatus = "CANCELED";
    }

    public void reject() {
        requirePending();
        orderStatus = "REJECTED";
    }

    private void requirePending() {
        if (!"PENDING".equals(orderStatus)) {
            throw new GeneralException(OrderErrorCode.ORDER_STATUS_CONFLICT);
        }
    }

    public void markDelivered() {
        if (!"ACCEPTED".equals(orderStatus)) {
            throw new GeneralException(OrderErrorCode.ORDER_STATUS_CONFLICT);
        }
        orderStatus = "DELIVERED";
    }

    public void confirmReceipt() {
        if (!"DELIVERED".equals(orderStatus)) {
            throw new GeneralException(OrderErrorCode.ORDER_STATUS_CONFLICT);
        }
        orderStatus = "RECEIVED";
    }

    public void markPaid() {
        if (!"RECEIVED".equals(orderStatus)) {
            throw new GeneralException(OrderErrorCode.ORDER_STATUS_CONFLICT);
        }
        orderStatus = "PAID";
    }

    public void completePayment(LocalDateTime completedAt) {
        if (!"PAID".equals(orderStatus)) {
            throw new GeneralException(OrderErrorCode.ORDER_STATUS_CONFLICT);
        }
        fullyPaidAt = java.util.Objects.requireNonNull(completedAt);
        orderStatus = "COMPLETED";
    }

    @Builder
    public Order(
            String orderNumber,
            Company buyer,
            String itemName,
            BigDecimal quantity,
            BigDecimal orderAmount,
            LocalDate deliveryDueDate,
            String deliveryLocation,
            LocalDate expectedPaymentDate,
            String orderStatus,
            LocalDateTime acceptedAt,
            LocalDateTime fullyPaidAt,
            Company supplier,
            Order parentOrder
    ) {
        this.orderNumber = orderNumber;
        if (buyer == null || buyer.getId() == null || supplier == null || supplier.getId() == null) {
            throw new IllegalArgumentException("Persisted order parties are required");
        }
        this.buyerId = buyer.getId();
        this.itemName = itemName;
        this.quantity = quantity;
        this.orderAmount = orderAmount;
        this.deliveryDueDate = deliveryDueDate;
        this.deliveryLocation = deliveryLocation;
        this.expectedPaymentDate = expectedPaymentDate;
        this.orderStatus = orderStatus;
        this.acceptedAt = acceptedAt;
        this.fullyPaidAt = fullyPaidAt;
        this.supplierId = supplier.getId();
        this.parentOrder = parentOrder;
    }
}

