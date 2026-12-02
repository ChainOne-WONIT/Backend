package wonit.chainone.backend.domain.credit.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.credit.entity.ApplicationConsent;

public interface ApplicationConsentRepository extends JpaRepository<ApplicationConsent, Long> {
}
