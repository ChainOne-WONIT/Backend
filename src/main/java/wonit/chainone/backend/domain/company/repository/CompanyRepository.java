package wonit.chainone.backend.domain.company.repository;

import java.util.Optional;
import java.util.List;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.dto.response.CounterpartyResponse;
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
}
