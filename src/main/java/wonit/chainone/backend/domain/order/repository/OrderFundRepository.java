package wonit.chainone.backend.domain.order.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.order.entity.Order;

// 생산자금·한도 신청에서 보는 발주 조회
public interface OrderFundRepository extends JpaRepository<Order, Long> {
    @Query("""
            select o from Order o join fetch o.buyer join fetch o.supplier
            where o.id = :orderId
            """)
    Optional<Order> findWithPartiesById(@Param("orderId") Long orderId);

    // 내가 받은 발주 중 수락된 발주의 발주처
    @Query("""
            select distinct o.buyer from Order o
            where o.supplier.id = :supplierId and o.acceptedAt is not null
            """)
    List<Company> findAcceptedBuyers(@Param("supplierId") Long supplierId);

    @Query("""
            select count(o) > 0 from Order o
            where o.supplier.id = :supplierId and o.buyer.id = :buyerId and o.acceptedAt is not null
            """)
    boolean existsAccepted(@Param("supplierId") Long supplierId, @Param("buyerId") Long buyerId);
}
