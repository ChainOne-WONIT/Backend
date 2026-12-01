package wonit.chainone.backend.domain.company.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.company.entity.Company;
import wonit.chainone.backend.domain.company.enums.CompanyStatus;

public interface CompanyRepository extends JpaRepository<Company, Long> {
    Optional<Company> findByLoginId(String loginId);
    boolean existsByLoginId(String loginId);
    boolean existsByBusinessNumber(String businessNumber);
    long countByStatus(CompanyStatus status);
}
