package wonit.chainone.backend.domain.order.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.order.entity.Delivery;

public interface DeliveryRepository extends JpaRepository<Delivery, Long> {
    Optional<Delivery> findFirstByOrderIdOrderByIdDesc(Long orderId);
}
