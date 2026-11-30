package wonit.chainone.backend.domain.company.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.entity.CreditInfo;

public interface CreditInfoRepository extends JpaRepository<CreditInfo, Long> {

    /**
     * 기업마다 가장 최근에 추가된 credit_info 한 줄을 조회합니다.
     * companyName이 null이면 모든 기업을, 값이 있으면 이름에 그 글자가 들어간 기업만 조회합니다.
     */
    @Query("""
            SELECT creditInfo FROM CreditInfo creditInfo
            JOIN FETCH creditInfo.company company
            WHERE creditInfo.id = (
                SELECT MAX(latest.id) FROM CreditInfo latest
                WHERE latest.company = creditInfo.company
            )
            AND (:companyName IS NULL OR company.companyName LIKE CONCAT('%', :companyName, '%'))
            ORDER BY company.id
            """)
    List<CreditInfo> findLatestByCompanyName(@Param("companyName") String companyName);

    /** 기업의 가장 최근 credit_info 한 줄 */
    Optional<CreditInfo> findTopByCompanyIdOrderByIdDesc(Long companyId);

    /** 여러 기업의 credit_info 전체를 오래된 순으로 조회합니다. (수정 이력의 직전 줄 비교용) */
    List<CreditInfo> findByCompanyIdInOrderByIdAsc(Collection<Long> companyIds);
}
