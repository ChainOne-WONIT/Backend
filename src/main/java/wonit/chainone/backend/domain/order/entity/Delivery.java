package wonit.chainone.backend.domain.order.entity;

import jakarta.persistence.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Builder;
import lombok.Getter;
import lombok.NoArgsConstructor;
import wonit.chainone.backend.global.common.BaseEntity;
import wonit.chainone.backend.global.exception.GeneralException;
import wonit.chainone.backend.domain.order.exception.OrderErrorCode;

@Getter
@Entity
@Table(name = "deliveries")
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Delivery extends BaseEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "delivery_id")
    private Long id;

    @Column(name = "delivery_date")
    private LocalDate deliveryDate;

    @Column(name = "registered_at")
    private LocalDateTime registeredAt;

    @Column(name = "is_delayed")
    private Boolean delayed;

    @Column(name = "receipt_confirmed_at")
    private LocalDateTime receiptConfirmedAt;

    @Column(name = "is_auto_confirmed")
    private Boolean autoConfirmed;

    @Column(name = "payment_deadline")
    private LocalDate paymentDeadline;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "order_id", nullable = false)
    private Order order;

    public void confirmReceipt(LocalDateTime confirmedAt, boolean automatic) {
        if (receiptConfirmedAt != null) {
            throw new GeneralException(OrderErrorCode.DELIVERY_STATE_CONFLICT);
        }
        receiptConfirmedAt = java.util.Objects.requireNonNull(confirmedAt);
        autoConfirmed = automatic;
    }

    @Builder
    public Delivery(
            LocalDate deliveryDate,
            LocalDateTime registeredAt,
            Boolean delayed,
            LocalDateTime receiptConfirmedAt,
            Boolean autoConfirmed,
            LocalDate paymentDeadline,
            Order order
    ) {
        this.deliveryDate = deliveryDate;
        this.registeredAt = registeredAt;
        this.delayed = delayed;
        this.receiptConfirmedAt = receiptConfirmedAt;
        this.autoConfirmed = autoConfirmed;
        this.paymentDeadline = paymentDeadline;
        this.order = order;
    }
}

