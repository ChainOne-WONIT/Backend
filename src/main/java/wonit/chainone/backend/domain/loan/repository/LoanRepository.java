package wonit.chainone.backend.domain.loan.repository;

import jakarta.persistence.LockModeType;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.loan.entity.Loan;
import wonit.chainone.backend.domain.loan.enums.LoanReviewStatus;
import wonit.chainone.backend.domain.loan.enums.LoanStatus;

public interface LoanRepository extends JpaRepository<Loan, Long> {
    boolean existsByOrderIdAndStatusNot(Long orderId, LoanStatus status);

    List<Loan> findByOrderIdAndStatusIn(Long orderId, Collection<LoanStatus> statuses);

    long countByReviewStatus(LoanReviewStatus reviewStatus);

    long countByStatus(LoanStatus status);

    // 아직 갚는 중인 대출(실행·연체)의 대출금 합계
    @Query("""
            select coalesce(sum(l.loanAmount), 0) from Loan l
            where l.status in (wonit.chainone.backend.domain.loan.enums.LoanStatus.EXECUTED,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.OVERDUE)
            """)
    BigDecimal sumOutstandingLoanAmount();

    @Query("""
            select coalesce(sum(l.loanAmount), 0) from Loan l
            where l.status in (wonit.chainone.backend.domain.loan.enums.LoanStatus.EXECUTED,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.OVERDUE,
                               wonit.chainone.backend.domain.loan.enums.LoanStatus.REPAID)
            """)
    BigDecimal sumExecutedPrincipal();

    // 거절할 대출을 잠그고 대출 받은 기업까지 읽는다
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select l from Loan l join fetch l.order o join fetch o.supplier
            where l.id = :loanId
            """)
    Optional<Loan> findForReview(@Param("loanId") Long loanId);

    // 승인할 대출과 그 한도 행을 함께 잠근다 (동시 승인·한도 초과 방지)
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select l from Loan l
            join fetch l.order o join fetch o.supplier
            join fetch l.creditLimit
            where l.id = :loanId
            """)
    Optional<Loan> findForApproval(@Param("loanId") Long loanId);

    /**
     * 대출 목록을 최근 신청 순으로 조회합니다. 신청 기업은 근거 발주의 수주 기업(supplier)입니다.
     * companyName·companyId가 null이면 그 조건으로 거르지 않습니다.
     */
    @Query("""
            SELECT loan FROM Loan loan
            JOIN FETCH loan.order loanOrder
            JOIN FETCH loanOrder.supplier supplier
            JOIN FETCH loanOrder.buyer buyer
            WHERE loan.status IN :statuses
            AND (:companyName IS NULL OR supplier.companyName LIKE CONCAT('%', :companyName, '%'))
            AND (:companyId IS NULL OR supplier.id = :companyId)
            ORDER BY loan.createdAt DESC, loan.id DESC
            """)
    List<Loan> search(
            @Param("statuses") Collection<LoanStatus> statuses,
            @Param("companyName") String companyName,
            @Param("companyId") Long companyId
    );

    /** 대출 상세에 필요한 발주·기업·한도·계좌·처리 직원을 함께 조회합니다. */
    @Query("""
            SELECT loan FROM Loan loan
            JOIN FETCH loan.order loanOrder
            JOIN FETCH loanOrder.supplier
            JOIN FETCH loanOrder.buyer
            JOIN FETCH loan.creditLimit creditLimit
            JOIN FETCH creditLimit.limitApplication application
            JOIN FETCH application.account
            LEFT JOIN FETCH loan.employee
            WHERE loan.id = :loanId
            """)
    Optional<Loan> findDetailById(@Param("loanId") Long loanId);
}