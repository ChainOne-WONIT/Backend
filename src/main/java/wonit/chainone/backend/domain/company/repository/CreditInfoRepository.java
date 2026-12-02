package wonit.chainone.backend.domain.company.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.company.entity.CreditInfo;

public interface CreditInfoRepository extends JpaRepository<CreditInfo, Long> {
    Optional<CreditInfo> findFirstByCompanyIdOrderByIdDesc(Long companyId);
}
