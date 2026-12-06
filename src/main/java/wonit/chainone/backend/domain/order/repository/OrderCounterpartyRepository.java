package wonit.chainone.backend.domain.order.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.order.entity.Order;

/**
 * 나와 직접 발주를 주고받은 거래 상대와, 그 상대와의 발주를 찾는다.
 */
public interface OrderCounterpartyRepository extends JpaRepository<Order, Long> {
    @Query("""
            select distinct case when o.buyer.id = :companyId then o.supplier.id else o.buyer.id end
            from Order o
            where (o.buyer.id = :companyId or o.supplier.id = :companyId)
              and (o.orderStatus is null or o.orderStatus not in :excludedStatuses)
            """)
    List<Long> findCounterpartyIds(@Param("companyId") Long companyId,
                                   @Param("excludedStatuses") Collection<String> excludedStatuses);

    @Query("""
            select o from Order o
            where o.orderStatus in :statuses
              and ((o.buyer.id = :companyId and o.supplier.id in :counterpartyIds)
                or (o.supplier.id = :companyId and o.buyer.id in :counterpartyIds))
            """)
    List<Order> findWithCounterparties(@Param("companyId") Long companyId,
                                       @Param("counterpartyIds") Collection<Long> counterpartyIds,
                                       @Param("statuses") Collection<String> statuses);
}
