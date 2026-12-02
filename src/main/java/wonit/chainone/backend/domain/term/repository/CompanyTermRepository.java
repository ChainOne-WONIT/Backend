package wonit.chainone.backend.domain.term.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;

public interface CompanyTermRepository extends JpaRepository<CompanyTerm, Long> {
    Optional<CompanyTerm> findByCompanyIdAndTermId(Long companyId, Long termId);
}
