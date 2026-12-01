package wonit.chainone.backend.domain.credit.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import wonit.chainone.backend.domain.credit.entity.Grade;

public interface GradeRepository extends JpaRepository<Grade, Long> {
    Optional<Grade> findFirstByCompanyIdOrderByIdDesc(Long companyId);
}
