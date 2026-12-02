package wonit.chainone.backend.domain.company.repository;

import java.util.Optional;
import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    Optional<Company> findByLoginId(String loginId);
    boolean existsByLoginId(String loginId);
    boolean existsByBusinessNumber(String businessNumber);
    long countByStatus(CompanyStatus status);

    @Query("""
            select c from Company c
            where c.status in :statuses
              and (:companyName = '' or locate(lower(:companyName), lower(c.companyName)) > 0)
            order by c.createdAt desc, c.id desc
            """)
    List<Company> findSignupApplications(@Param("statuses") Collection<CompanyStatus> statuses,
            @Param("companyName") String companyName);

    @Query("""
            select count(c) > 0 from Company c
            where c.id <> :companyId and replace(c.businessNumber, '-', '') = :businessNumber
            """)
    boolean existsOtherBusinessNumber(@Param("companyId") Long companyId,
            @Param("businessNumber") String businessNumber);

    boolean existsByLoginIdAndIdNot(String loginId, Long id);
}
