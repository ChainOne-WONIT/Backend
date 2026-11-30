package wonit.chainone.backend.domain.company.repository;

import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse;
import wonit.chainone.backend.domain.company.dto.response.PublicCompanyResponse;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.company.entity.Company;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    Optional<Company> findByLoginId(String loginId);
    boolean existsByLoginId(String loginId);
    boolean existsByBusinessNumber(String businessNumber);

    @Query("""
            select new wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse(
                c.id, c.companyName, c.businessNumber)
            from Company c
            where c.status = :status and c.id <> :companyId
            order by c.id
            """)
    List<CounterpartyResponse> findCounterparties(@Param("companyId") Long companyId,
                                                  @Param("status") CompanyStatus status);

    @Query("""
            select new wonit.chainone.backend.domain.company.dto.response.PublicCompanyResponse(
                c.id, c.companyName, c.ceoName, c.industry, c.businessNumber, c.establishedOn,
                c.address, c.phone, c.companyUrl, c.stockCode)
            from Company c
            where c.status = :status and c.id <> :companyId
              and (:query = '' or locate(:query, c.companyName) > 0
                   or locate(:query, c.industry) > 0 or locate(:query, c.businessNumber) > 0
                   or (replace(:query, '-', '') <> '' and
                       locate(replace(:query, '-', ''), replace(c.businessNumber, '-', '')) > 0))
            order by c.id
            """)
    List<PublicCompanyResponse> searchCompanies(@Param("companyId") Long companyId,
            @Param("status") CompanyStatus status, @Param("query") String query);
}
