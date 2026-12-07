package wonit.chainone.backend.domain.trade.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.entity.CreditInfo;

public interface CreditInfoRepository extends JpaRepository<CreditInfo, Long> {
    /**
     * 기업마다 최신 credit_info 한 줄을 플래그 조건에 맞춰 조회합니다.
     * 최신은 기업마다 id가 가장 큰(가장 나중에 추가된) 행입니다.
     * 기업명·등급 조건은 RDS 데이터이므로 서비스에서 거릅니다.
     */
    @Query("""
            select c from CreditInfo c
            where not exists (
                select 1 from CreditInfo newer
                where newer.companyId = c.companyId
                  and newer.id > c.id
            )
              and (:delinquency = false or c.hasDelinquency = true)
              and (:taxArrears = false or c.hasTaxArrears = true)
              and (:bankruptcy = false or c.hasBankruptcy = true or c.hasRehabilitation = true)
            order by c.companyId
            """)
    List<CreditInfo> searchLatest(
            @Param("delinquency") boolean delinquency,
            @Param("taxArrears") boolean taxArrears,
            @Param("bankruptcy") boolean bankruptcy);

    /** 기업의 최신 credit_info 한 줄. 목록과 같은 기준(id가 가장 큰 행)입니다. */
    Optional<CreditInfo> findTopByCompanyIdOrderByIdDesc(Long companyId);

    /** 여러 기업의 credit_info 전체를 오래된 순으로 조회합니다. (수정 이력의 직전 줄 비교용) */
    List<CreditInfo> findByCompanyIdInOrderByIdAsc(Collection<Long> companyIds);
}
