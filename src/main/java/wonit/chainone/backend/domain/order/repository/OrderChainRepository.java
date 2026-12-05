package wonit.chainone.backend.domain.order.repository;

import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import wonit.chainone.backend.domain.order.entity.Order;

/**
 * 발주 체인 조회. 수락된 발주만 체인에 넣는다.
 */
public interface OrderChainRepository extends Repository<Order, Long> {
    @Query("""
            select o from Order o join fetch o.buyer join fetch o.supplier
            where o.acceptedAt is not null
            order by o.id
            """)
    List<Order> findAccepted();
}
