package wonit.chainone.backend.domain.order.repository;

import java.util.List;
import java.util.Optional;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.order.entity.Order;

public interface OrderRepository extends JpaRepository<Order, Long> {
    long countByBuyerIdAndSupplierId(Long buyerId, Long supplierId);
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select o from Order o where o.id = :orderId")
    Optional<Order> findByIdForUpdate(@Param("orderId") Long orderId);

    @Query("""
            select o from Order o
            where (:includeSent = true and o.buyerId = :companyId
                    and (:todoOnly = false or o.orderStatus in ('DELIVERED', 'RECEIVED')))
               or (:includeReceived = true and o.supplierId = :companyId
                    and (:todoOnly = false or o.orderStatus = 'PENDING'))
            """)
    List<Order> findCompanyOrders(
            @Param("companyId") Long companyId,
            @Param("includeSent") boolean includeSent,
            @Param("includeReceived") boolean includeReceived,
            @Param("todoOnly") boolean todoOnly,
            Pageable pageable
    );

    @Query("""
            select o from Order o
            where o.id = :orderId
              and (o.buyerId = :companyId or o.supplierId = :companyId)
            """)
    Optional<Order> findByIdAndParticipantId(
            @Param("orderId") Long orderId,
            @Param("companyId") Long companyId
    );
}
