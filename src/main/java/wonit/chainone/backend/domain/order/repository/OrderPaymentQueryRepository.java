package wonit.chainone.backend.domain.order.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.order.entity.OrderPayment;
import wonit.chainone.backend.domain.order.enums.ReceiptStatus;

// 은행 직원이 보는 대금 지급 목록
public interface OrderPaymentQueryRepository extends JpaRepository<OrderPayment, Long> {
    @Query("""
            select p from OrderPayment p
            join fetch p.order o join fetch o.buyer b join fetch o.supplier s
            where (:receiptStatus is null or p.receiptStatus = :receiptStatus)
              and (:companyName is null
                   or lower(b.companyName) like lower(concat('%', :companyName, '%'))
                   or lower(s.companyName) like lower(concat('%', :companyName, '%')))
            order by o.expectedPaymentDate asc, p.id asc
            """)
    List<OrderPayment> search(@Param("receiptStatus") ReceiptStatus receiptStatus,
                              @Param("companyName") String companyName);
}
