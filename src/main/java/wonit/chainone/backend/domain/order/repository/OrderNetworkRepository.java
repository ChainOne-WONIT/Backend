package wonit.chainone.backend.domain.order.repository;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.order.entity.Order;

/**
 * 거래 관계(누가 누구에게 납품하는지)를 따라가는 발주 조회.
 * 취소·반려된 발주는 거래 관계로 보지 않는다.
 */
public interface OrderNetworkRepository extends Repository<Order, Long> {
    @Query("""
            select o from Order o join fetch o.buyer join fetch o.supplier
            where o.supplier.id in :supplierIds
              and (o.orderStatus is null or o.orderStatus not in ('CANCELED', 'REJECTED'))
            """)
    List<Order> findActiveBySuppliers(@Param("supplierIds") Collection<Long> supplierIds);

    @Query("""
            select o from Order o join fetch o.buyer join fetch o.supplier
            where o.buyer.id in :buyerIds
              and (o.orderStatus is null or o.orderStatus not in ('CANCELED', 'REJECTED'))
            """)
    List<Order> findActiveByBuyers(@Param("buyerIds") Collection<Long> buyerIds);

}
