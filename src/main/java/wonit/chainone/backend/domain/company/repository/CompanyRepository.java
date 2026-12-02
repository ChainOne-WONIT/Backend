package wonit.chainone.backend.domain.company.repository;

import jakarta.persistence.LockModeType;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    Optional<Company> findByLoginId(String loginId);
    boolean existsByLoginId(String loginId);
    boolean existsByBusinessNumber(String businessNumber);
    long countByStatus(CompanyStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select c from Company c where c.id = :companyId")
    Optional<Company> findCompanyForUpdate(@Param("companyId") Long companyId);

    @Query("""
            select c from Company c
            where (:lockedOnly = false or c.locked = true)
              and (:query = ''
                   or locate(lower(:query), lower(c.companyName)) > 0
                   or locate(lower(:query), lower(c.loginId)) > 0
                   or locate(:query, c.businessNumber) > 0
                   or (:numberQuery <> '' and locate(:numberQuery, replace(c.businessNumber, '-', '')) > 0))
            order by c.id desc
            """)
    List<Company> findCompanyAccounts(@Param("query") String query, @Param("numberQuery") String numberQuery,
            @Param("lockedOnly") boolean lockedOnly);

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
