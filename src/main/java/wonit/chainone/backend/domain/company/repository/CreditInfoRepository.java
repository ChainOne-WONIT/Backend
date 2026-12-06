package wonit.chainone.backend.domain.company.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.entity.CreditInfo;
import wonit.chainone.backend.domain.credit.enums.GradeStatus;

public interface CreditInfoRepository extends JpaRepository<CreditInfo, Long> {

    /**
     * 기업마다 최신 credit_info 한 줄을 검색 조건에 맞춰 조회합니다.
     * 최신은 정보 기준일(baseDate)이 가장 늦은 행이고, 기준일이 같으면 id가 큰 행입니다.
     * 조건 값이 null이거나 false이면 그 조건으로 거르지 않습니다.
     * 등급 조건은 기업의 최신 등급(산출일시가 가장 늦은 등급)으로 비교합니다.
     */
    @Query("""
            SELECT creditInfo FROM CreditInfo creditInfo
            JOIN FETCH creditInfo.company company
            WHERE NOT EXISTS (
                SELECT 1 FROM CreditInfo newer
                WHERE newer.company = creditInfo.company
                AND (
                    newer.baseDate > creditInfo.baseDate
                    OR (newer.baseDate = creditInfo.baseDate AND newer.id > creditInfo.id)
                )
            )
            AND (:companyName IS NULL OR company.companyName LIKE CONCAT('%', :companyName, '%'))
            AND (:delinquency = false OR creditInfo.hasDelinquency = true)
            AND (:taxArrears = false OR creditInfo.hasTaxArrears = true)
            AND (:bankruptcy = false OR creditInfo.hasBankruptcy = true OR creditInfo.hasRehabilitation = true)
            AND (:gradeStatus IS NULL OR EXISTS (
                SELECT 1 FROM Grade grade
                WHERE grade.company = company
                AND grade.gradeStatus = :gradeStatus
                AND NOT EXISTS (
                    SELECT 1 FROM Grade newerGrade
                    WHERE newerGrade.company = grade.company
                    AND (
                        newerGrade.calculatedAt > grade.calculatedAt
                        OR (newerGrade.calculatedAt = grade.calculatedAt AND newerGrade.id > grade.id)
                    )
                )
            ))
            ORDER BY company.id
            """)
    List<CreditInfo> searchLatest(
            @Param("companyName") String companyName,
            @Param("gradeStatus") GradeStatus gradeStatus,
            @Param("delinquency") boolean delinquency,
            @Param("taxArrears") boolean taxArrears,
            @Param("bankruptcy") boolean bankruptcy
    );

    /** 기업의 최신 credit_info 한 줄. 목록과 같은 기준(정보 기준일이 가장 늦고, 같으면 id가 큰 행)입니다. */
    Optional<CreditInfo> findTopByCompanyIdOrderByBaseDateDescIdDesc(Long companyId);

    /** 여러 기업의 credit_info 전체를 오래된 순으로 조회합니다. (수정 이력의 직전 줄 비교용) */
    List<CreditInfo> findByCompanyIdInOrderByIdAsc(Collection<Long> companyIds);
}
