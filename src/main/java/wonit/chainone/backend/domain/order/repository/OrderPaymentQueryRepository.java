package wonit.chainone.backend.domain.order.repository;

import java.util.Collection;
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
            join fetch p.order o
            where (:receiptStatus is null or p.receiptStatus = :receiptStatus)
            order by o.expectedPaymentDate asc, p.id asc
            """)
    List<OrderPayment> search(@Param("receiptStatus") ReceiptStatus receiptStatus);

    /** 구매자 또는 공급자가 companyIds에 든 결제만 조회합니다. */
    @Query("""
            select p from OrderPayment p
            join fetch p.order o
            where (:receiptStatus is null or p.receiptStatus = :receiptStatus)
              and (o.buyerId in :companyIds or o.supplierId in :companyIds)
            order by o.expectedPaymentDate asc, p.id asc
            """)
    List<OrderPayment> searchByParties(@Param("receiptStatus") ReceiptStatus receiptStatus,
                                       @Param("companyIds") Collection<Long> companyIds);
}
