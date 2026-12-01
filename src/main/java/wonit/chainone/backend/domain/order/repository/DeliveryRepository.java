package wonit.chainone.backend.domain.order.repository;

import java.util.Optional;
import java.util.List;
import java.time.LocalDateTime;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.order.entity.Delivery;

public interface DeliveryRepository extends JpaRepository<Delivery, Long> {
    Optional<Delivery> findFirstByOrderIdOrderByIdDesc(Long orderId);

    @Query("""
            select d.order.id from Delivery d
            where d.order.id > :afterOrderId and d.order.orderStatus = 'DELIVERED'
              and d.receiptConfirmedAt is null and d.registeredAt <= :cutoff
              and not exists (select newer.id from Delivery newer
                              where newer.order.id = d.order.id and newer.id > d.id)
            order by d.order.id
            """)
    List<Long> findUnconfirmedOrderIds(@Param("cutoff") LocalDateTime cutoff,
            @Param("afterOrderId") long afterOrderId, Pageable pageable);
}
