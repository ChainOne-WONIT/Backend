package wonit.chainone.backend.domain.trade.repository;

import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.entity.CreditInfo;

public interface CreditInfoRepository extends JpaRepository<CreditInfo, Long> {
    @Query("""
            select c from CreditInfo c
            where not exists (
                select 1 from CreditInfo newer
                where newer.companyId = c.companyId
                  and (newer.baseDate > c.baseDate
                    or (newer.baseDate = c.baseDate and newer.id > c.id)
                    or (c.baseDate is null and (newer.baseDate is not null
                      or (newer.baseDate is null and newer.id > c.id))))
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

    Optional<CreditInfo> findTopByCompanyIdOrderByBaseDateDescIdDesc(Long companyId);
}
