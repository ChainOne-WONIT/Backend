package wonit.chainone.backend.domain.order.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.order.entity.OrderPayment;

public interface OrderPaymentRepository extends JpaRepository<OrderPayment, Long> {
    Optional<OrderPayment> findFirstByOrderIdOrderByIdDesc(Long orderId);
}
