package wonit.chainone.backend.domain.credit.repository;

import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import wonit.chainone.backend.domain.credit.entity.ApplicationConsent;

public interface ApplicationConsentRepository extends JpaRepository<ApplicationConsent, Long> {
    @Query("""
            select consent from ApplicationConsent consent join fetch consent.term
            where consent.limitApplication.id = :applicationId
            order by consent.agreedAt, consent.id
            """)
    List<ApplicationConsent> findByApplicationIdWithTerm(@Param("applicationId") Long applicationId);
}
