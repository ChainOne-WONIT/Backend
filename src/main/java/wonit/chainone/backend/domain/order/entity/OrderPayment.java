package wonit.chainone.backend.domain.order.entity;

import jakarta.persistence.*;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;
import wonit.chainone.backend.global.common.BaseEntity;
import wonit.chainone.backend.domain.order.exception.OrderErrorCode;
import wonit.chainone.backend.global.exception.GeneralException;

@Getter
@Entity
@Table(name = "order_payments")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class OrderPayment extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "order_payments_id")
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    @Column(name = "payment_date")
    private LocalDate paymentDate;

    @Column(name = "payment_amount", nullable = false, precision = 19, scale = 2)
    private BigDecimal paymentAmount;

    @Column(name = "registered_at")
    private LocalDateTime registeredAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "receipt_status", nullable = false)
    private ReceiptStatus receiptStatus;

    @Column(name = "received_at")
    private LocalDateTime receivedAt;

    public void confirmReceipt(LocalDateTime receivedAt) {
        requireUnconfirmedReceipt();
        this.receivedAt = java.util.Objects.requireNonNull(receivedAt);
        receiptStatus = ReceiptStatus.RECEIVED;
    }

    public void reportNotReceived() {
        requireUnconfirmedReceipt();
        receiptStatus = ReceiptStatus.NOT_RECEIVED;
    }

    private void requireUnconfirmedReceipt() {
        if (receiptStatus != ReceiptStatus.PENDING && receiptStatus != ReceiptStatus.NOT_RECEIVED) {
            throw new GeneralException(OrderErrorCode.PAYMENT_STATE_CONFLICT);
        }
    }

    @Builder
    public OrderPayment(
            Order order,
            LocalDate paymentDate,
            BigDecimal paymentAmount,
            LocalDateTime registeredAt,
            ReceiptStatus receiptStatus,
            LocalDateTime receivedAt
    ) {
        this.order = order;
        this.paymentDate = paymentDate;
        this.paymentAmount = paymentAmount;
        this.registeredAt = registeredAt;
        this.receiptStatus = receiptStatus;
        this.receivedAt = receivedAt;
    }
}

