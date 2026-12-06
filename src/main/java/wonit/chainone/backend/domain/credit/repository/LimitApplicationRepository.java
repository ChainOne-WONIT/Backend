package wonit.chainone.backend.domain.credit.repository;

import jakarta.persistence.LockModeType;
import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.credit.entity.LimitApplication;
import wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus;

public interface LimitApplicationRepository extends JpaRepository<LimitApplication, Long> {
    long countByStatus(LimitApplicationStatus status);

    long countByStatusIn(Collection<LimitApplicationStatus> statuses);

    @Query(value = """
            select a from LimitApplication a
            join fetch a.supplierCompany s join fetch a.buyerCompany
            where (:fromAt is null or a.createdAt >= :fromAt)
              and (:untilAt is null or a.createdAt < :untilAt)
              and (:companyName is null or lower(s.companyName) like lower(concat('%', :companyName, '%')))
              and (:status is null or a.status = :status)
            """, countQuery = """
            select count(a) from LimitApplication a join a.supplierCompany s
            where (:fromAt is null or a.createdAt >= :fromAt)
              and (:untilAt is null or a.createdAt < :untilAt)
              and (:companyName is null or lower(s.companyName) like lower(concat('%', :companyName, '%')))
              and (:status is null or a.status = :status)
            """)
    Page<LimitApplication> search(
            @Param("fromAt") LocalDateTime fromAt,
            @Param("untilAt") LocalDateTime untilAt,
            @Param("companyName") String companyName,
            @Param("status") LimitApplicationStatus status,
            Pageable pageable);

    @Query("""
            select a.status, count(a) from LimitApplication a join a.supplierCompany s
            where (:fromAt is null or a.createdAt >= :fromAt)
              and (:untilAt is null or a.createdAt < :untilAt)
              and (:companyName is null or lower(s.companyName) like lower(concat('%', :companyName, '%')))
            group by a.status
            """)
    List<Object[]> countByStatusForDashboard(
            @Param("fromAt") LocalDateTime fromAt,
            @Param("untilAt") LocalDateTime untilAt,
            @Param("companyName") String companyName);

    @Query("""
            select a from LimitApplication a
            join fetch a.supplierCompany s join fetch a.buyerCompany
            where a.status in :statuses
              and (:fromAt is null or a.createdAt >= :fromAt)
              and (:untilAt is null or a.createdAt < :untilAt)
              and (:companyName is null or lower(s.companyName) like lower(concat('%', :companyName, '%')))
            order by a.createdAt desc, a.id desc
            """)
    List<LimitApplication> findPendingPreview(
            @Param("statuses") Collection<LimitApplicationStatus> statuses,
            @Param("fromAt") LocalDateTime fromAt,
            @Param("untilAt") LocalDateTime untilAt,
            @Param("companyName") String companyName,
            Pageable pageable);

    @Query("""
            select a from LimitApplication a
            join fetch a.supplierCompany join fetch a.buyerCompany
            left join fetch a.creditInfo join fetch a.account
            left join fetch a.basisOrder
            where a.id = :id
            """)
    Optional<LimitApplication> findDetailById(@Param("id") Long id);

    /** 업체별로 처음 최종 승인(APPROVED)된 신청 ID. 그 뒤에 들어온 신청은 재심사로 본다 [supplierId, minId] */
    @Query("""
            select a.supplierCompany.id, min(a.id) from LimitApplication a
            where a.status = wonit.chainone.backend.domain.credit.enums.LimitApplicationStatus.APPROVED
              and a.supplierCompany.id in :supplierIds
            group by a.supplierCompany.id
            """)
    List<Object[]> findFirstApprovedIds(@Param("supplierIds") Collection<Long> supplierIds);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from LimitApplication a join fetch a.supplierCompany where a.id = :id")
    Optional<LimitApplication> findForGuarantee(@Param("id") Long id);
}
