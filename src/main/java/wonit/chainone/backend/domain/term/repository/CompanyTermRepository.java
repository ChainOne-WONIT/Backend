package wonit.chainone.backend.domain.term.repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.term.entity.CompanyTerm;

public interface CompanyTermRepository extends JpaRepository<CompanyTerm, Long> {
    @Query("""
            select ct from CompanyTerm ct join fetch ct.term
            where ct.company.id in :companyIds and ct.agreed = true
            """)
    List<CompanyTerm> findAgreedByCompanies(@Param("companyIds") Collection<Long> companyIds);

    Optional<CompanyTerm> findByCompanyIdAndTermId(Long companyId, Long termId);
}
